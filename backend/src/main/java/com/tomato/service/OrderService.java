package com.tomato.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.tomato.dispatch.DispatchService;
import com.tomato.dto.CreateOrderRequest;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.OrderItemDto;
import com.tomato.dto.OrderResponse;
import com.tomato.dto.UpdateOrderStatusRequest;
import com.tomato.entity.DispatchJob;
import com.tomato.entity.IdempotencyRecord;
import com.tomato.entity.Order;
import com.tomato.entity.OrderItem;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.User;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.location.GeoUtils;
import com.tomato.repository.IdempotencyRecordRepository;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.tracking.TrackingService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderService
{
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final SequenceGeneratorService sequenceGenerator;
    private final MongoTemplate mongoTemplate;
    private final DispatchService dispatchService;
    private final TrackingService trackingService;

    public OrderService(OrderRepository orderRepository,
                        UserRepository userRepository,
                        IdempotencyRecordRepository idempotencyRecordRepository,
                        SequenceGeneratorService sequenceGenerator,
                        MongoTemplate mongoTemplate,
                        DispatchService dispatchService,
                        TrackingService trackingService)
    {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.sequenceGenerator = sequenceGenerator;
        this.mongoTemplate = mongoTemplate;
        this.dispatchService = dispatchService;
        this.trackingService = trackingService;
    }

    public CreateOrderResult createOrder(CreateOrderRequest request,
                                         String idempotencyKey,
                                         AuthenticatedUser actor)
    {
        if (actor.getRole() != UserRole.CUSTOMER && actor.getRole() != UserRole.ADMIN)
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only customers can create orders");
        }

        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey.trim()
                : null;

        if (normalizedKey != null)
        {
            Optional<IdempotencyRecord> existingRecord =
                    idempotencyRecordRepository.findByUserIdAndIdempotencyKey(actor.getId(), normalizedKey);
            if (existingRecord.isPresent())
            {
                Order existingOrder = orderRepository.findById(existingRecord.get().getOrderId())
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                                "Idempotency key already used for an unavailable order"));
                return new CreateOrderResult(toResponse(existingOrder), true);
            }
        }

        User restaurant = userRepository.findById(request.getRestaurantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Restaurant not found: " + request.getRestaurantId()));
        if (restaurant.getRole() != UserRole.RESTAURANT)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Specified restaurantId does not belong to a RESTAURANT user");
        }

        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemDto dto : request.getItems())
        {
            BigDecimal price = dto.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            items.add(new OrderItem(dto.getName().trim(), dto.getQuantity(), price));
            total = total.add(price.multiply(BigDecimal.valueOf(dto.getQuantity())));
        }
        total = total.setScale(2, RoundingMode.HALF_UP);

        Instant now = Instant.now();
        long orderId = sequenceGenerator.generateSequence("orders");

        // Reserve the idempotency key atomically BEFORE creating the order to prevent race duplicates.
        IdempotencyRecord idempotencyRecord = null;
        if (normalizedKey != null)
        {
            idempotencyRecord = new IdempotencyRecord();
            idempotencyRecord.setUserId(actor.getId());
            idempotencyRecord.setIdempotencyKey(normalizedKey);
            idempotencyRecord.setOrderId(orderId);
            idempotencyRecord.setCreatedAt(now);
            try
            {
                idempotencyRecord = idempotencyRecordRepository.insert(idempotencyRecord);
            }
            catch (DuplicateKeyException ex)
            {
                IdempotencyRecord winner = idempotencyRecordRepository
                        .findByUserIdAndIdempotencyKey(actor.getId(), normalizedKey)
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                                "Duplicate idempotency key conflict"));
                Order existingOrder = orderRepository.findById(winner.getOrderId())
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                                "Order for idempotency key is not yet available"));
                return new CreateOrderResult(toResponse(existingOrder), true);
            }
        }

        Order order = new Order();
        order.setId(orderId);
        order.setCustomerId(actor.getId());
        order.setRestaurantId(restaurant.getId());
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setItems(items);
        order.setTotalAmount(total);
        order.setDeliveryAddress(request.getDeliveryAddress());
        order.setIdempotencyKey(normalizedKey);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);

        if (request.getRestaurantLocation() != null)
        {
            order.setRestaurantLocation(new GeoJsonPoint(
                    request.getRestaurantLocation().getLng(),
                    request.getRestaurantLocation().getLat()));
        }
        else if (restaurant.getDefaultLocation() != null)
        {
            order.setRestaurantLocation(restaurant.getDefaultLocation());
        }

        if (request.getDeliveryLocation() != null)
        {
            order.setDeliveryLocation(new GeoJsonPoint(
                    request.getDeliveryLocation().getLng(),
                    request.getDeliveryLocation().getLat()));
        }

        try
        {
            Order saved = orderRepository.save(order);
            return new CreateOrderResult(toResponse(saved), false);
        }
        catch (RuntimeException ex)
        {
            if (idempotencyRecord != null)
            {
                idempotencyRecordRepository.deleteById(idempotencyRecord.getId());
            }
            throw ex;
        }
    }

    public OrderResponse getOrder(Long orderId, AuthenticatedUser actor)
    {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
        validateReadAccess(order, actor);
        return toResponse(order);
    }

    public List<OrderResponse> getOrdersForActor(AuthenticatedUser actor)
    {
        List<Order> orders = switch (actor.getRole())
        {
            case CUSTOMER -> orderRepository.findByCustomerId(actor.getId());
            case RESTAURANT -> orderRepository.findByRestaurantId(actor.getId());
            case RIDER -> orderRepository.findByRiderId(actor.getId());
            case ADMIN -> orderRepository.findAll();
        };
        return orders.stream()
                .sorted((a, b) ->
                {
                    Instant t1 = a.getCreatedAt() != null ? a.getCreatedAt() : Instant.EPOCH;
                    Instant t2 = b.getCreatedAt() != null ? b.getCreatedAt() : Instant.EPOCH;
                    return t2.compareTo(t1);
                })
                .map(this::toResponse)
                .toList();
    }

    public OrderResponse updateStatus(Long orderId, UpdateOrderStatusRequest request, AuthenticatedUser actor)
    {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));

        OrderStatus currentStatus = order.getStatus();
        OrderStatus targetStatus = request.getStatus();

        if (!OrderStateMachine.canTransition(currentStatus, targetStatus))
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Illegal order status transition from " + currentStatus + " to " + targetStatus);
        }

        validateTransitionPermission(order, targetStatus, actor);

        if (targetStatus == OrderStatus.ACCEPTED && order.getPaymentStatus() != PaymentStatus.SUCCEEDED)
        {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Order can only be ACCEPTED after confirmed payment");
        }

        if (targetStatus == OrderStatus.READY && order.getPaymentStatus() != PaymentStatus.SUCCEEDED)
        {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Order can only be marked READY after confirmed payment");
        }

        if (targetStatus == OrderStatus.PICKED_UP && order.getRiderId() == null)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Order cannot be PICKED_UP before a rider is assigned");
        }

        Instant now = Instant.now();
        Update update = new Update()
                .set("status", targetStatus)
                .set("updatedAt", now);

        switch (targetStatus)
        {
            case ACCEPTED -> update.set("acceptedAt", now);
            case READY -> update.set("readyAt", now);
            case PICKED_UP -> update.set("pickedUpAt", now);
            case DELIVERED -> update.set("deliveredAt", now);
            case CANCELLED ->
            {
                update.set("cancelledAt", now);
                if (request.getReason() != null && !request.getReason().isBlank())
                {
                    update.set("cancelReason", request.getReason().trim());
                }
            }
            default -> { }
        }

        // Conditional atomic update guarantees concurrent requests cannot apply stale transitions.
        Order updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(orderId).and("status").is(currentStatus)),
                update,
                FindAndModifyOptions.options().returnNew(true),
                Order.class
        );

        if (updated == null)
        {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Order status was modified concurrently; please retry");
        }

        if (targetStatus == OrderStatus.READY)
        {
            dispatchService.enqueueDispatch(orderId);
            trackingService.publishOrderEvent(updated, "ORDER_STATUS_UPDATE", null, "PENDING",
                    "Finding Nearby Rider");
        }
        else if (targetStatus == OrderStatus.PICKED_UP)
        {
            trackingService.publishOrderEvent(updated, "DELIVERY_PICKED_UP", null, "ASSIGNED",
                    "Order Picked Up");
        }
        else if (targetStatus == OrderStatus.DELIVERED)
        {
            dispatchService.releaseAssignmentForOrder(orderId, "COMPLETED");
            trackingService.publishOrderEvent(updated, "DELIVERY_COMPLETED", null, "ASSIGNED",
                    "Delivered");
        }
        else if (targetStatus == OrderStatus.CANCELLED)
        {
            dispatchService.cancelDispatchForOrder(orderId);
            dispatchService.releaseAssignmentForOrder(orderId, "CANCELLED");
            trackingService.publishOrderEvent(updated, "ORDER_STATUS_UPDATE", null, "CANCELLED",
                    "Order Cancelled");
        }
        else
        {
            trackingService.publishStatusUpdate(updated, "ORDER_STATUS_UPDATE");
        }
        return toResponse(updated);
    }

    public void validateReadAccess(Order order, AuthenticatedUser actor)
    {
        if (actor.getRole() == UserRole.ADMIN)
        {
            return;
        }
        if (actor.getRole() == UserRole.CUSTOMER && actor.getId().equals(order.getCustomerId()))
        {
            return;
        }
        if (actor.getRole() == UserRole.RESTAURANT && actor.getId().equals(order.getRestaurantId()))
        {
            return;
        }
        if (actor.getRole() == UserRole.RIDER && actor.getId().equals(order.getRiderId()))
        {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to access this order");
    }

    private void validateTransitionPermission(Order order, OrderStatus target, AuthenticatedUser actor)
    {
        if (actor.getRole() == UserRole.ADMIN)
        {
            return;
        }

        switch (target)
        {
            case ACCEPTED, READY ->
            {
                if (actor.getRole() != UserRole.RESTAURANT || !actor.getId().equals(order.getRestaurantId()))
                {
                    throw new ApiException(HttpStatus.FORBIDDEN,
                            "Only the owning restaurant can move an order to " + target);
                }
            }
            case PICKED_UP, DELIVERED ->
            {
                if (actor.getRole() != UserRole.RIDER || !actor.getId().equals(order.getRiderId()))
                {
                    throw new ApiException(HttpStatus.FORBIDDEN,
                            "Only the assigned rider can move an order to " + target);
                }
            }
            case CANCELLED ->
            {
                boolean isOwnerCustomer = actor.getRole() == UserRole.CUSTOMER
                        && actor.getId().equals(order.getCustomerId());
                boolean isOwnerRestaurant = actor.getRole() == UserRole.RESTAURANT
                        && actor.getId().equals(order.getRestaurantId());
                if (!isOwnerCustomer && !isOwnerRestaurant)
                {
                    throw new ApiException(HttpStatus.FORBIDDEN,
                            "Only the customer or restaurant owning this order can cancel it");
                }
            }
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported target status: " + target);
        }
    }

    public OrderResponse toResponse(Order order)
    {
        OrderResponse response = new OrderResponse();
        response.setId(order.getId());
        response.setCustomerId(order.getCustomerId());
        if (order.getCustomerId() != null)
        {
            userRepository.findById(order.getCustomerId())
                    .map(User::getName)
                    .ifPresent(response::setCustomerName);
        }
        response.setRestaurantId(order.getRestaurantId());
        if (order.getRestaurantId() != null)
        {
            userRepository.findById(order.getRestaurantId())
                    .map(User::getName)
                    .ifPresent(response::setRestaurantName);
        }
        response.setRiderId(order.getRiderId());
        if (order.getRiderId() != null)
        {
            userRepository.findById(order.getRiderId())
                    .map(User::getName)
                    .ifPresent(response::setRiderName);
            RiderLocation loc = mongoTemplate.findById(order.getRiderId(), RiderLocation.class);
            if (loc != null)
            {
                response.setEtaMinutes(GeoUtils.estimateEtaMinutes(
                        order.getStatus(),
                        loc.getLat(),
                        loc.getLng(),
                        order.getRestaurantLocation(),
                        order.getDeliveryLocation(),
                        25.0
                ));
            }
        }
        DispatchJob job = mongoTemplate.findOne(
                Query.query(Criteria.where("orderId").is(order.getId())),
                DispatchJob.class
        );
        if (job != null)
        {
            response.setDispatchStatus(job.getStatus());
            response.setDispatchReason(job.getFailureReason());
        }
        response.setStatus(order.getStatus());
        response.setPaymentStatus(order.getPaymentStatus());
        response.setItems(order.getItems().stream()
                .map(i -> new OrderItemDto(i.getName(), i.getQuantity(), i.getUnitPrice()))
                .toList());
        response.setTotalAmount(order.getTotalAmount());
        if (order.getRestaurantLocation() != null)
        {
            response.setRestaurantLocation(new GeoPointDto(
                    order.getRestaurantLocation().getY(),
                    order.getRestaurantLocation().getX()));
        }
        if (order.getDeliveryLocation() != null)
        {
            response.setDeliveryLocation(new GeoPointDto(
                    order.getDeliveryLocation().getY(),
                    order.getDeliveryLocation().getX()));
        }
        response.setDeliveryAddress(order.getDeliveryAddress());
        response.setCancelReason(order.getCancelReason());
        response.setCreatedAt(order.getCreatedAt());
        response.setUpdatedAt(order.getUpdatedAt());
        response.setAcceptedAt(order.getAcceptedAt());
        response.setReadyAt(order.getReadyAt());
        response.setPickedUpAt(order.getPickedUpAt());
        response.setDeliveredAt(order.getDeliveredAt());
        response.setCancelledAt(order.getCancelledAt());
        return response;
    }

    public record CreateOrderResult(OrderResponse order, boolean duplicate)
    {
    }
}
