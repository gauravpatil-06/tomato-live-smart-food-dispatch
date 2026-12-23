package com.tomato.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.config.AppProperties;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.SupportAskRequest;
import com.tomato.dto.SupportAskResponse;
import com.tomato.entity.Order;
import com.tomato.entity.Payment;
import com.tomato.entity.RiderAssignment;
import com.tomato.entity.RiderLocation;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.exception.ApiException;
import com.tomato.location.GeoUtils;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.PaymentRepository;
import com.tomato.repository.RiderAssignmentRepository;
import com.tomato.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class SupportService
{
    private static final Logger log = LoggerFactory.getLogger(SupportService.class);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final PaymentRepository paymentRepository;
    private final RiderAssignmentRepository assignmentRepository;
    private final RiderLocationService riderLocationService;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public SupportService(OrderRepository orderRepository,
                          OrderService orderService,
                          PaymentRepository paymentRepository,
                          RiderAssignmentRepository assignmentRepository,
                          RiderLocationService riderLocationService,
                          AppProperties appProperties,
                          ObjectMapper objectMapper)
    {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.paymentRepository = paymentRepository;
        this.assignmentRepository = assignmentRepository;
        this.riderLocationService = riderLocationService;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    public SupportAskResponse ask(SupportAskRequest request, AuthenticatedUser actor)
    {
        Order order = orderRepository.findById(request.getOrderId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Order not found: " + request.getOrderId()));

        orderService.validateReadAccess(order, actor);

        Optional<Payment> paymentOpt = paymentRepository.findByOrderId(order.getId());
        PaymentStatus paymentStatus = paymentOpt.map(Payment::getStatus).orElse(order.getPaymentStatus());

        Optional<RiderAssignment> assignmentOpt = assignmentRepository.findByOrderIdAndActiveTrue(order.getId());
        Long riderId = assignmentOpt.map(RiderAssignment::getRiderId).orElse(order.getRiderId());

        RiderLocation location = null;
        GeoPointDto riderPoint = null;
        Integer etaMinutes = null;
        boolean riderOnline = false;
        Instant now = Instant.now();

        if (riderId != null)
        {
            location = riderLocationService.findLatestLocation(riderId).orElse(null);
            if (location != null)
            {
                riderPoint = new GeoPointDto(location.getLat(), location.getLng());
                riderOnline = riderLocationService.isRiderOnline(location, now);
                etaMinutes = GeoUtils.estimateEtaMinutes(
                        order.getStatus(),
                        location.getLat(),
                        location.getLng(),
                        order.getRestaurantLocation(),
                        order.getDeliveryLocation(),
                        appProperties.getDispatch().getAverageSpeedKmh()
                );
            }
        }

        String delayReason = classifyDelayReason(order, paymentStatus, riderId, etaMinutes, now);
        String facts = buildFactsSummary(order, paymentStatus, riderId, riderPoint, riderOnline, etaMinutes, delayReason);

        String answer = callGroqIfConfigured(facts, request.getQuestion());
        String source = "GROQ";
        if (answer == null)
        {
            answer = buildFallbackAnswer(order, paymentStatus, riderId, riderPoint, riderOnline, etaMinutes, delayReason);
            source = "DATABASE_FALLBACK";
        }

        SupportAskResponse response = new SupportAskResponse();
        response.setOrderId(order.getId());
        response.setOrderStatus(order.getStatus());
        response.setPaymentStatus(paymentStatus);
        response.setRiderId(riderId);
        response.setRiderLocation(riderPoint);
        response.setEtaMinutes(etaMinutes);
        response.setDelayReason(delayReason);
        response.setAnswer(answer);
        response.setSource(source);
        return response;
    }

    public String classifyDelayReason(Order order,
                                      PaymentStatus paymentStatus,
                                      Long riderId,
                                      Integer etaMinutes,
                                      Instant now)
    {
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED)
        {
            return "NO_DELAY";
        }
        if (order.getStatus() == OrderStatus.PLACED && paymentStatus != PaymentStatus.SUCCEEDED)
        {
            long waitedMinutes = order.getCreatedAt() != null
                    ? Duration.between(order.getCreatedAt(), now).toMinutes()
                    : 0;
            return waitedMinutes >= 5 ? "PAYMENT_DELAY" : "NO_DELAY";
        }
        if (order.getStatus() == OrderStatus.ACCEPTED)
        {
            long prepMinutes = order.getAcceptedAt() != null
                    ? Duration.between(order.getAcceptedAt(), now).toMinutes()
                    : 0;
            return prepMinutes >= 20 ? "RESTAURANT_PREPARATION_DELAY" : "NO_DELAY";
        }
        if (order.getStatus() == OrderStatus.READY && riderId == null)
        {
            long waitingMinutes = order.getReadyAt() != null
                    ? Duration.between(order.getReadyAt(), now).toMinutes()
                    : 0;
            return waitingMinutes >= 5 ? "RIDER_ASSIGNMENT_DELAY" : "NO_DELAY";
        }
        if (order.getStatus() == OrderStatus.PICKED_UP)
        {
            long travelMinutes = order.getPickedUpAt() != null
                    ? Duration.between(order.getPickedUpAt(), now).toMinutes()
                    : 0;
            if ((etaMinutes != null && etaMinutes > 25) || travelMinutes >= 30)
            {
                return "RIDER_TRAVEL_DELAY";
            }
            return "NO_DELAY";
        }
        return "UNKNOWN_REASON";
    }

    private String callGroqIfConfigured(String facts, String question)
    {
        String apiKey = appProperties.getGroq().getApiKey();
        if (apiKey == null || apiKey.isBlank())
        {
            return null;
        }
        String model = appProperties.getGroq().getModel();
        if (model == null || model.isBlank())
        {
            model = "llama-3.3-70b-versatile";
        }

        try
        {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            int timeoutMs = appProperties.getGroq().getTimeoutMs();
            factory.setConnectTimeout(timeoutMs);
            factory.setReadTimeout(timeoutMs);

            RestClient client = RestClient.builder()
                    .requestFactory(factory)
                    .baseUrl(appProperties.getGroq().getApiUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.trim())
                    .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .build();

            String systemPrompt = "You are Tomato Live customer support. Answer concisely using ONLY the verified "
                    + "database facts provided below. Never invent order status, payment status, rider location, "
                    + "or ETA. If a detail is unavailable, clearly state that it is unavailable.";

            Map<String, Object> body = Map.of(
                    "model", model,
                    "temperature", 0.1,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", "Verified facts:\n" + facts + "\n\nCustomer question: " + question)
                    )
            );

            String rawResponse = client.post()
                    .body(body)
                    .retrieve()
                    .body(String.class);

            if (rawResponse == null || rawResponse.isBlank())
            {
                return null;
            }
            JsonNode root = objectMapper.readTree(rawResponse);
            String content = root.path("choices").path(0).path("message").path("content").asText(null);
            return (content != null && !content.isBlank()) ? content.trim() : null;
        }
        catch (Exception ex)
        {
            log.warn("Groq API call failed; falling back to verified database summary: {}", ex.getMessage());
            return null;
        }
    }

    private String buildFactsSummary(Order order,
                                     PaymentStatus paymentStatus,
                                     Long riderId,
                                     GeoPointDto riderPoint,
                                     boolean riderOnline,
                                     Integer etaMinutes,
                                     String delayReason)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("order_id: ").append(order.getId()).append('\n');
        sb.append("order_status: ").append(order.getStatus()).append('\n');
        sb.append("payment_status: ").append(paymentStatus != null ? paymentStatus : "UNAVAILABLE").append('\n');
        sb.append("rider_assigned: ").append(riderId != null ? "YES (rider_id=" + riderId + ")" : "NO").append('\n');
        if (riderPoint != null)
        {
            sb.append("rider_location: lat=").append(riderPoint.getLat())
                    .append(", lng=").append(riderPoint.getLng())
                    .append(" (online=").append(riderOnline).append(")\n");
        }
        else
        {
            sb.append("rider_location: UNAVAILABLE\n");
        }
        sb.append("eta_minutes: ").append(etaMinutes != null ? etaMinutes : "UNAVAILABLE").append('\n');
        sb.append("delay_classification: ").append(delayReason);
        return sb.toString();
    }

    private String buildFallbackAnswer(Order order,
                                       PaymentStatus paymentStatus,
                                       Long riderId,
                                       GeoPointDto riderPoint,
                                       boolean riderOnline,
                                       Integer etaMinutes,
                                       String delayReason)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("Order #").append(order.getId())
                .append(" is currently ").append(order.getStatus()).append(". ");
        sb.append("Payment status is ").append(paymentStatus != null ? paymentStatus : "unavailable").append(". ");

        if (riderId != null)
        {
            sb.append("Rider #").append(riderId).append(" is assigned");
            if (riderPoint != null)
            {
                sb.append(" (last location: ")
                        .append(riderPoint.getLat()).append(", ").append(riderPoint.getLng())
                        .append(riderOnline ? ", online" : ", currently offline")
                        .append(")");
            }
            else
            {
                sb.append(" (live location is currently unavailable)");
            }
            sb.append(". ");
        }
        else
        {
            sb.append("No rider has been assigned yet. ");
        }

        if (etaMinutes != null)
        {
            sb.append("Estimated ETA is ").append(etaMinutes).append(" minute(s). ");
        }
        else
        {
            sb.append("ETA is currently unavailable. ");
        }

        if (!"NO_DELAY".equals(delayReason))
        {
            sb.append("Delay classification: ").append(delayReason).append(".");
        }
        return sb.toString().trim();
    }
}
