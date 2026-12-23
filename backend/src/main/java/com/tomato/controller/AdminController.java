package com.tomato.controller;

import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.tomato.dto.OrderResponse;
import com.tomato.entity.DispatchJob;
import com.tomato.entity.Order;
import com.tomato.entity.PaymentWebhookEvent;
import com.tomato.entity.RiderAssignment;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.RiderOffer;
import com.tomato.entity.User;
import com.tomato.enums.OfferStatus;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.UserRole;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.PaymentWebhookEventRepository;
import com.tomato.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Real-time system metrics and overview (ADMIN role required)")
public class AdminController
{
    private final MongoTemplate mongoTemplate;
    private final OrderService orderService;
    private final RiderLocationService riderLocationService;
    private final PaymentWebhookEventRepository webhookEventRepository;

    public AdminController(MongoTemplate mongoTemplate,
                           OrderService orderService,
                           RiderLocationService riderLocationService,
                           PaymentWebhookEventRepository webhookEventRepository)
    {
        this.mongoTemplate = mongoTemplate;
        this.orderService = orderService;
        this.riderLocationService = riderLocationService;
        this.webhookEventRepository = webhookEventRepository;
    }

    @GetMapping("/overview")
    @Operation(summary = "Get real-time platform analytics from MongoDB")
    public ResponseEntity<Map<String, Object>> overview()
    {
        Instant now = Instant.now();
        List<User> allUsers = mongoTemplate.findAll(User.class);
        long totalUsers = allUsers.size();
        Map<Long, String> userAccountTypes = new java.util.HashMap<>();
        long seededUsers = 0;
        long registeredUsers = 0;
        long evaluationUsers = 0;
        long verificationUsers = 0;
        for (User u : allUsers)
        {
            String type = classifyUser(u);
            userAccountTypes.put(u.getId(), type);
            switch (type)
            {
                case "EVALUATION" -> evaluationUsers++;
                case "VERIFICATION" -> verificationUsers++;
                case "SEEDED" -> seededUsers++;
                default -> registeredUsers++;
            }
        }
        Map<String, Long> accountBreakdown = new LinkedHashMap<>();
        accountBreakdown.put("SEEDED", seededUsers);
        accountBreakdown.put("REGISTERED", registeredUsers);
        accountBreakdown.put("EVALUATION", evaluationUsers);
        accountBreakdown.put("VERIFICATION", verificationUsers);

        long totalOrders = mongoTemplate.count(new Query(), Order.class);

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        EnumMap<OrderStatus, Long> enumMap = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values())
        {
            long count = mongoTemplate.count(Query.query(Criteria.where("status").is(status)), Order.class);
            enumMap.put(status, count);
            statusCounts.put(status.name(), count);
        }

        long activeOrders = enumMap.get(OrderStatus.PLACED)
                + enumMap.get(OrderStatus.ACCEPTED)
                + enumMap.get(OrderStatus.READY)
                + enumMap.get(OrderStatus.PICKED_UP);

        List<User> riders = mongoTemplate.find(Query.query(Criteria.where("role").is(UserRole.RIDER)), User.class);
        long availableRiders = 0;
        long busyRiders = 0;
        long assignedRiders = 0;
        List<Map<String, Object>> riderActivity = new java.util.ArrayList<>();

        for (User rider : riders)
        {
            RiderLocation loc = riderLocationService.findLatestLocation(rider.getId()).orElse(null);
            boolean online = riderLocationService.isRiderOnline(loc, now);
            if (rider.getActiveAssignmentsCount() > 0)
            {
                assignedRiders++;
            }
            if (rider.getActiveAssignmentsCount() >= rider.getRiderCapacity() && rider.getRiderCapacity() > 0)
            {
                busyRiders++;
            }
            else if (online && rider.getActiveAssignmentsCount() < rider.getRiderCapacity())
            {
                availableRiders++;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("riderId", rider.getId());
            row.put("name", rider.getName());
            row.put("email", rider.getEmail());
            row.put("accountType", userAccountTypes.getOrDefault(rider.getId(), classifyUser(rider)));
            row.put("online", online);
            row.put("activeAssignments", rider.getActiveAssignmentsCount());
            row.put("capacity", rider.getRiderCapacity());
            row.put("lastUpdatedAt", loc != null ? loc.getUpdatedAt() : null);
            row.put("lat", loc != null ? loc.getLat() : null);
            row.put("lng", loc != null ? loc.getLng() : null);
            riderActivity.add(row);
        }

        Query recentQuery = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(10);
        List<OrderResponse> recentOrders = mongoTemplate.find(recentQuery, Order.class)
                .stream().map(orderService::toResponse).toList();

        Map<Long, String> orderAccountTypes = new LinkedHashMap<>();
        for (OrderResponse ro : recentOrders)
        {
            orderAccountTypes.put(ro.getId(), classifyOrder(ro, userAccountTypes));
        }

        long evalOrdersCount = mongoTemplate.findAll(Order.class).stream()
                .filter(o -> "EVALUATION".equals(userAccountTypes.get(o.getCustomerId()))
                        || "EVALUATION".equals(userAccountTypes.get(o.getRestaurantId()))
                        || "EVALUATION".equals(userAccountTypes.get(o.getRiderId())))
                .count();
        long verificationOrdersCount = mongoTemplate.findAll(Order.class).stream()
                .filter(o -> "VERIFICATION".equals(userAccountTypes.get(o.getCustomerId())))
                .count();

        long paymentEventsCount = webhookEventRepository.count();
        List<PaymentWebhookEvent> recentWebhookEvents = mongoTemplate.find(
                new Query().with(Sort.by(Sort.Direction.DESC, "receivedAt")).limit(10),
                PaymentWebhookEvent.class
        );

        long pendingOffersCount = mongoTemplate.count(
                Query.query(Criteria.where("status").is(OfferStatus.PENDING).and("expiresAt").gt(now)),
                RiderOffer.class
        );
        long assignedDeliveries = mongoTemplate.count(
                Query.query(Criteria.where("active").is(true)),
                RiderAssignment.class
        );
        long unassignedReadyOrders = mongoTemplate.count(
                Query.query(Criteria.where("status").is(OrderStatus.READY).and("riderId").is(null)),
                Order.class
        );
        long failedDispatchAttempts = mongoTemplate.count(
                Query.query(Criteria.where("status").is("EXHAUSTED")),
                DispatchJob.class
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalUsers", totalUsers);
        payload.put("totalOrders", totalOrders);
        payload.put("activeOrders", activeOrders);
        payload.put("completedDeliveries", enumMap.get(OrderStatus.DELIVERED));
        payload.put("cancelledOrders", enumMap.get(OrderStatus.CANCELLED));
        payload.put("totalRiders", riders.size());
        payload.put("availableRiders", availableRiders);
        payload.put("busyRiders", busyRiders);
        payload.put("assignedRiders", assignedRiders);
        payload.put("pendingOffersCount", pendingOffersCount);
        payload.put("assignedDeliveries", assignedDeliveries);
        payload.put("unassignedReadyOrders", unassignedReadyOrders);
        payload.put("failedDispatchAttempts", failedDispatchAttempts);
        payload.put("statusDistribution", statusCounts);
        payload.put("recentOrders", recentOrders);
        payload.put("orderAccountTypes", orderAccountTypes);
        payload.put("accountBreakdown", accountBreakdown);
        payload.put("evaluationOrdersCount", evalOrdersCount);
        payload.put("verificationOrdersCount", verificationOrdersCount);
        payload.put("riderActivity", riderActivity);
        payload.put("paymentEventsCount", paymentEventsCount);
        payload.put("recentPaymentEvents", recentWebhookEvents);
        payload.put("database", mongoTemplate.getDb().getName());
        payload.put("timestamp", now);

        return ResponseEntity.ok(payload);
    }

    private String classifyUser(User user)
    {
        if (user == null)
        {
            return "REGISTERED";
        }
        String email = user.getEmail() != null ? user.getEmail().toLowerCase() : "";
        String name = user.getName() != null ? user.getName().toLowerCase() : "";
        if (email.startsWith("atlas-verify") || name.startsWith("atlas verify"))
        {
            return "VERIFICATION";
        }
        if (email.startsWith("eval-") || email.endsWith("@tomato.local")
                || name.startsWith("eval "))
        {
            return "EVALUATION";
        }
        if (email.endsWith("@tomatolive.in") || email.endsWith("@example.in"))
        {
            return "SEEDED";
        }
        return "REGISTERED";
    }

    private String classifyOrder(OrderResponse order, Map<Long, String> userAccountTypes)
    {
        String cType = userAccountTypes.getOrDefault(order.getCustomerId(), "REGISTERED");
        String rType = userAccountTypes.getOrDefault(order.getRestaurantId(), "REGISTERED");
        String rdType = order.getRiderId() != null
                ? userAccountTypes.getOrDefault(order.getRiderId(), "REGISTERED")
                : "";
        if ("VERIFICATION".equals(cType) || "Atlas Verification Test".equalsIgnoreCase(order.getDeliveryAddress()))
        {
            return "VERIFICATION";
        }
        if ("EVALUATION".equals(cType) || "EVALUATION".equals(rType) || "EVALUATION".equals(rdType))
        {
            return "EVALUATION";
        }
        if ("SEEDED".equals(cType) && "SEEDED".equals(rType))
        {
            return "SEEDED";
        }
        return "REGISTERED";
    }
}
