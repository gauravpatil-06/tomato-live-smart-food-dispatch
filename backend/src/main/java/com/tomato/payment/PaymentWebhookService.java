package com.tomato.payment;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.config.AppProperties;
import com.tomato.dto.PaymentWebhookResponse;
import com.tomato.entity.Order;
import com.tomato.entity.Payment;
import com.tomato.entity.PaymentWebhookEvent;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.exception.ApiException;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.PaymentWebhookEventRepository;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.tracking.TrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PaymentWebhookService
{
    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final SequenceGeneratorService sequenceGenerator;
    private final MongoTemplate mongoTemplate;
    private final TransactionTemplate transactionTemplate;
    private final TrackingService trackingService;

    public PaymentWebhookService(AppProperties appProperties,
                                 ObjectMapper objectMapper,
                                 OrderRepository orderRepository,
                                 PaymentWebhookEventRepository webhookEventRepository,
                                 SequenceGeneratorService sequenceGenerator,
                                 MongoTemplate mongoTemplate,
                                 TransactionTemplate transactionTemplate,
                                 TrackingService trackingService)
    {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.sequenceGenerator = sequenceGenerator;
        this.mongoTemplate = mongoTemplate;
        this.transactionTemplate = transactionTemplate;
        this.trackingService = trackingService;
    }

    public PaymentWebhookResponse processWebhook(byte[] rawBody, String signatureHeader)
    {
        String secret = appProperties.getPayment().getWebhookSecret();
        if (secret == null || secret.isBlank())
        {
            throw new IllegalStateException("PAYMENT_WEBHOOK_SECRET environment variable must be configured");
        }

        if (signatureHeader == null || signatureHeader.isBlank())
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Missing X-Signature header");
        }

        ParsedSignature parsed = parseSignatureHeader(signatureHeader);
        validateTimestampFreshness(parsed.timestampSeconds());

        String rawBodyString = new String(rawBody, StandardCharsets.UTF_8);
        String expectedHex = computeHmacSha256Hex(secret, parsed.timestampSeconds() + "." + rawBodyString);

        if (!constantTimeEquals(expectedHex, parsed.signatureHex()))
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature");
        }

        WebhookPayload payload = parsePayload(rawBody);

        Order[] acceptedOrderHolder = new Order[1];
        PaymentWebhookResponse response;
        if (appProperties.getMongodb().isTransactionsEnabled())
        {
            response = transactionTemplate.execute(
                    status -> handleVerifiedEvent(payload, parsed.timestampSeconds(), acceptedOrderHolder));
        }
        else
        {
            response = handleVerifiedEvent(payload, parsed.timestampSeconds(), acceptedOrderHolder);
        }
        if (acceptedOrderHolder[0] != null)
        {
            trackingService.publishStatusUpdate(acceptedOrderHolder[0], "ORDER_STATUS_UPDATE");
        }
        return response;
    }

    private PaymentWebhookResponse handleVerifiedEvent(WebhookPayload payload,
                                                       long signatureTimestamp,
                                                       Order[] acceptedOrderHolder)
    {
        Instant now = Instant.now();

        // Atomically insert webhook event ID to reject duplicates even under concurrent delivery.
        PaymentWebhookEvent event = new PaymentWebhookEvent();
        event.setEventId(payload.eventId());
        event.setEventType(payload.eventType());
        event.setOrderId(payload.orderId());
        event.setAmount(payload.amount());
        event.setStatus("RECEIVED");
        event.setSignatureTimestamp(signatureTimestamp);
        event.setReceivedAt(now);

        try
        {
            webhookEventRepository.insert(event);
        }
        catch (DuplicateKeyException ex)
        {
            log.info("Duplicate payment webhook event rejected: {}", payload.eventId());
            throw new ApiException(HttpStatus.CONFLICT,
                    "Duplicate webhook event already processed: " + payload.eventId());
        }

        Order order = orderRepository.findById(payload.orderId())
                .orElseThrow(() ->
                {
                    markEventStatus(payload.eventId(), "ORDER_NOT_FOUND");
                    return new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + payload.orderId());
                });

        if ("payment.failed".equals(payload.eventType()))
        {
            Order failedOrder = mongoTemplate.findAndModify(
                    Query.query(Criteria.where("_id").is(order.getId())
                            .and("status").is(OrderStatus.PLACED)
                            .and("paymentStatus").ne(PaymentStatus.SUCCEEDED)),
                    new Update()
                            .set("paymentStatus", PaymentStatus.FAILED)
                            .set("updatedAt", now),
                    FindAndModifyOptions.options().returnNew(true),
                    Order.class
            );
            markEventStatus(payload.eventId(), "PAYMENT_FAILED");
            if (failedOrder != null)
            {
                acceptedOrderHolder[0] = failedOrder;
            }
            return new PaymentWebhookResponse(payload.eventId(), payload.orderId(),
                    "FAILED", "Payment failure recorded; restaurant acceptance remains blocked");
        }

        if (!"payment.succeeded".equals(payload.eventType()))
        {
            markEventStatus(payload.eventId(), "IGNORED");
            return new PaymentWebhookResponse(payload.eventId(), payload.orderId(),
                    "IGNORED", "Unhandled event type: " + payload.eventType());
        }

        if (order.getTotalAmount() == null || payload.amount().compareTo(order.getTotalAmount()) != 0)
        {
            markEventStatus(payload.eventId(), "FAILED_AMOUNT_MISMATCH");
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Payment amount does not match order total");
        }

        if (order.getStatus() == OrderStatus.CANCELLED)
        {
            markEventStatus(payload.eventId(), "FAILED_ORDER_CANCELLED");
            throw new ApiException(HttpStatus.CONFLICT, "Cannot accept payment for a cancelled order");
        }

        // Insert or verify unique payment document per order.
        Payment payment = new Payment();
        payment.setId(sequenceGenerator.generateSequence("payments"));
        payment.setOrderId(order.getId());
        payment.setAmount(payload.amount());
        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setEventId(payload.eventId());
        payment.setPaidAt(now);
        payment.setCreatedAt(now);

        try
        {
            mongoTemplate.insert(payment);
        }
        catch (DuplicateKeyException ex)
        {
            markEventStatus(payload.eventId(), "DUPLICATE_ORDER_PAYMENT");
            throw new ApiException(HttpStatus.CONFLICT, "Order payment has already been processed");
        }

        // IMPORTANT: Payment status and Order status stay separate.
        // Confirm payment only; order remains PLACED until the restaurant explicitly accepts or rejects it.
        Order updatedOrder = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(order.getId()).and("status").is(OrderStatus.PLACED)),
                new Update()
                        .set("paymentStatus", PaymentStatus.SUCCEEDED)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                Order.class
        );

        if (updatedOrder == null)
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Order is no longer in PLACED status for payment confirmation");
        }

        markEventStatus(payload.eventId(), "PROCESSED");
        acceptedOrderHolder[0] = updatedOrder;

        return new PaymentWebhookResponse(
                payload.eventId(),
                updatedOrder.getId(),
                "PROCESSED",
                "Payment confirmed. Waiting for restaurant acceptance."
        );
    }

    private void markEventStatus(String eventId, String status)
    {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(eventId)),
                new Update().set("status", status),
                PaymentWebhookEvent.class
        );
    }

    private ParsedSignature parseSignatureHeader(String header)
    {
        Long timestamp = null;
        String signature = null;

        String[] parts = header.split(",");
        for (String part : parts)
        {
            String trimmed = part.trim();
            if (trimmed.startsWith("t="))
            {
                try
                {
                    timestamp = Long.parseLong(trimmed.substring(2).trim());
                }
                catch (NumberFormatException ex)
                {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid timestamp in X-Signature header");
                }
            }
            else if (trimmed.startsWith("v1="))
            {
                signature = trimmed.substring(3).trim();
            }
        }

        if (timestamp == null || signature == null || signature.isBlank())
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "X-Signature header must follow format: t=<unix_seconds>,v1=<hex_signature>");
        }
        return new ParsedSignature(timestamp, signature);
    }

    private void validateTimestampFreshness(long timestampSeconds)
    {
        long nowSeconds = Instant.now().getEpochSecond();
        long tolerance = appProperties.getPayment().getToleranceSeconds();
        if (Math.abs(nowSeconds - timestampSeconds) > tolerance)
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Webhook signature timestamp is expired or invalid");
        }
    }

    public String computeHmacSha256Hex(String secret, String message)
    {
        try
        {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
            mac.init(keySpec);
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        }
        catch (NoSuchAlgorithmException | InvalidKeyException ex)
        {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    private boolean constantTimeEquals(String expectedHex, String providedHex)
    {
        byte[] a = expectedHex.toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] b = providedHex.toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private WebhookPayload parsePayload(byte[] rawBody)
    {
        try
        {
            JsonNode root = objectMapper.readTree(rawBody);
            String eventId = root.path("id").asText(null);
            String eventType = root.path("type").asText(null);
            JsonNode data = root.path("data");

            if (eventId == null || eventId.isBlank() || eventType == null || eventType.isBlank())
            {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Webhook payload must contain id and type");
            }
            if (!data.hasNonNull("order_id") || !data.hasNonNull("amount"))
            {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Webhook data must contain order_id and amount");
            }

            long orderId = data.get("order_id").asLong();
            BigDecimal amount = new BigDecimal(data.get("amount").asText());
            return new WebhookPayload(eventId.trim(), eventType.trim(), orderId, amount);
        }
        catch (ApiException ex)
        {
            throw ex;
        }
        catch (Exception ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed webhook JSON payload");
        }
    }

    private record ParsedSignature(long timestampSeconds, String signatureHex)
    {
    }

    private record WebhookPayload(String eventId, String eventType, Long orderId, BigDecimal amount)
    {
    }
}
