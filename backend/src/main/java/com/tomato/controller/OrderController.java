package com.tomato.controller;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tomato.config.AppProperties;
import com.tomato.dispatch.DispatchService;
import com.tomato.dto.CreateOrderRequest;
import com.tomato.dto.OrderResponse;
import com.tomato.dto.PaymentWebhookResponse;
import com.tomato.dto.UpdateOrderStatusRequest;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.payment.PaymentWebhookService;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.OrderService;
import com.tomato.tracking.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Order creation, lifecycle, and live SSE tracking APIs")
public class OrderController
{
    private final OrderService orderService;
    private final TrackingService trackingService;
    private final PaymentWebhookService paymentWebhookService;
    private final DispatchService dispatchService;
    private final AppProperties appProperties;

    public OrderController(OrderService orderService,
                           TrackingService trackingService,
                           PaymentWebhookService paymentWebhookService,
                           DispatchService dispatchService,
                           AppProperties appProperties)
    {
        this.orderService = orderService;
        this.trackingService = trackingService;
        this.paymentWebhookService = paymentWebhookService;
        this.dispatchService = dispatchService;
        this.appProperties = appProperties;
    }

    @PostMapping
    @Operation(summary = "Create an order (supports Idempotency-Key header)")
    public ResponseEntity<OrderResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal AuthenticatedUser user)
    {
        OrderService.CreateOrderResult result = orderService.createOrder(request, idempotencyKey, user);
        HttpStatus status = result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(result.order());
    }

    @GetMapping
    @Operation(summary = "List orders visible to the authenticated user")
    public ResponseEntity<List<OrderResponse>> listOrders(@AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(orderService.getOrdersForActor(user));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order details")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable("id") Long orderId,
                                                  @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(orderService.getOrder(orderId, user));
    }

    @PostMapping("/{id}/status")
    @Operation(summary = "Update order status following the strict state machine")
    public ResponseEntity<OrderResponse> updateStatus(@PathVariable("id") Long orderId,
                                                      @Valid @RequestBody UpdateOrderStatusRequest request,
                                                      @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(orderService.updateStatus(orderId, request, user));
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Trigger a server-signed mock payment webhook for the authenticated customer's order")
    public ResponseEntity<PaymentWebhookResponse> payOrder(@PathVariable("id") Long orderId,
                                                           @AuthenticationPrincipal AuthenticatedUser user)
    {
        OrderResponse order = orderService.getOrder(orderId, user);
        if (user.getRole() != UserRole.CUSTOMER && user.getRole() != UserRole.ADMIN)
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the owning customer or admin can pay for an order");
        }
        if (order.getPaymentStatus() == PaymentStatus.SUCCEEDED)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Order payment has already succeeded");
        }
        if (order.getStatus() == OrderStatus.CANCELLED)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot pay for a cancelled order");
        }
        if (order.getStatus() != OrderStatus.PLACED)
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Only PLACED orders can be paid (current status: " + order.getStatus() + ")");
        }

        String secret = appProperties.getPayment().getWebhookSecret();
        if (secret == null || secret.isBlank())
        {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Payment webhook secret is not configured on the server");
        }

        // Build and sign the webhook payload entirely on the backend so secrets never reach the browser.
        String eventId = "pay_ui_" + orderId + "_" + UUID.randomUUID().toString().substring(0, 8);
        String rawJson = "{\"id\":\"" + eventId
                + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":" + orderId
                + ",\"amount\":" + order.getTotalAmount().toPlainString() + "}}";
        long timestamp = Instant.now().getEpochSecond();
        String sigHex = paymentWebhookService.computeHmacSha256Hex(secret, timestamp + "." + rawJson);
        String signatureHeader = "t=" + timestamp + ",v1=" + sigHex;

        PaymentWebhookResponse response = paymentWebhookService.processWebhook(
                rawJson.getBytes(StandardCharsets.UTF_8),
                signatureHeader
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/dispatch/retry")
    @Operation(summary = "Safely retry automatic rider dispatch for an unassigned READY order")
    public ResponseEntity<OrderResponse> retryDispatch(@PathVariable("id") Long orderId,
                                                       @AuthenticationPrincipal AuthenticatedUser user)
    {
        OrderResponse order = orderService.getOrder(orderId, user);
        if (user.getRole() != UserRole.ADMIN)
        {
            if (user.getRole() != UserRole.RESTAURANT || !user.getId().equals(order.getRestaurantId()))
            {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Only the owning restaurant or admin can retry dispatch");
            }
        }
        if (order.getStatus() != OrderStatus.READY)
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Dispatch can only be retried for READY orders (current status: " + order.getStatus() + ")");
        }
        if (order.getRiderId() != null)
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Order is already assigned to rider #" + order.getRiderId());
        }
        if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED)
        {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Order payment must be SUCCEEDED before dispatch");
        }
        dispatchService.retryDispatchIfEligible(orderId);
        return ResponseEntity.ok(orderService.getOrder(orderId, user));
    }

    @GetMapping(value = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to live Server-Sent Events (SSE) order tracking")
    public SseEmitter trackOrder(@PathVariable("id") Long orderId,
                                 @AuthenticationPrincipal AuthenticatedUser user)
    {
        return trackingService.subscribe(orderId, user);
    }
}
