package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.config.AppProperties;
import com.tomato.dto.EvalActorsRequest;
import com.tomato.dto.EvalActorsResponse;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.LocationResponse;
import com.tomato.dto.LocationUpdateRequest;
import com.tomato.dto.SupportAskRequest;
import com.tomato.dto.SupportAskResponse;
import com.tomato.entity.Order;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.User;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.location.GeoUtils;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.PaymentRepository;
import com.tomato.repository.RiderAssignmentRepository;
import com.tomato.repository.RiderLocationRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.security.JwtService;
import com.tomato.service.EvalService;
import com.tomato.service.OrderService;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.service.SupportService;
import com.tomato.tracking.TrackingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(MockitoExtension.class)
class LocationSupportAndEvalTest
{
    @Mock
    private RiderLocationRepository riderLocationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private TrackingService trackingService;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private RiderAssignmentRepository assignmentRepository;
    @Mock
    private OrderService orderService;
    @Mock
    private SequenceGeneratorService sequenceGenerator;

    private AppProperties buildProps(boolean evalMode)
    {
        AppProperties props = new AppProperties();
        props.getEval().setMode(evalMode);
        props.getJwt().setSecret("test-jwt-secret-key-that-is-at-least-32-bytes-long");
        props.getJwt().setExpirationMs(3600000L);
        props.getDispatch().setRiderOfflineSeconds(60L);
        props.getDispatch().setAverageSpeedKmh(25.0);
        return props;
    }

    @Test
    void riderLocationUpdateAndOfflineDetection()
    {
        AppProperties props = buildProps(true);
        RiderLocationService service = new RiderLocationService(
                riderLocationRepository, userRepository, orderRepository,
                mongoTemplate, trackingService, props);

        User riderUser = new User();
        riderUser.setId(15L);
        riderUser.setRole(UserRole.RIDER);
        when(userRepository.findById(15L)).thenReturn(Optional.of(riderUser));
        when(riderLocationRepository.save(any(RiderLocation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.findByRiderIdAndStatusIn(eq(15L), any())).thenReturn(List.of());

        AuthenticatedUser riderActor = new AuthenticatedUser(15L, "r@test.com", UserRole.RIDER);
        LocationResponse resp = service.updateLocation(15L, new LocationUpdateRequest(18.5204, 73.8567), riderActor);
        assertEquals(18.5204, resp.getLat());
        assertEquals(73.8567, resp.getLng());
        assertTrue(resp.isOnline());

        RiderLocation fresh = new RiderLocation();
        fresh.setOnline(true);
        fresh.setUpdatedAt(Instant.now().minusSeconds(10));
        assertTrue(service.isRiderOnline(fresh, Instant.now()));

        RiderLocation stale = new RiderLocation();
        stale.setOnline(true);
        stale.setUpdatedAt(Instant.now().minusSeconds(90));
        assertFalse(service.isRiderOnline(stale, Instant.now()));

        AuthenticatedUser otherRider = new AuthenticatedUser(99L, "other@test.com", UserRole.RIDER);
        ApiException ex = assertThrows(ApiException.class,
                () -> service.updateLocation(15L, new LocationUpdateRequest(18.52, 73.85), otherRider));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void etaCalculationReturnsReasonableMinutes()
    {
        Integer eta = GeoUtils.estimateEtaMinutes(
                OrderStatus.PICKED_UP,
                18.5204, 73.8567,
                new GeoJsonPoint(73.8567, 18.5204),
                new GeoJsonPoint(73.8767, 18.5404),
                25.0
        );
        assertNotNull(eta);
        assertTrue(eta >= 1 && eta <= 20);
        assertEquals(0, GeoUtils.estimateEtaMinutes(
                OrderStatus.DELIVERED, 18.52, 73.85, null, null, 25.0));
    }

    @Test
    void supportFallbackUsesRealDbDataAndClassifiesDelays()
    {
        AppProperties props = buildProps(true);
        RiderLocationService locService = new RiderLocationService(
                riderLocationRepository, userRepository, orderRepository,
                mongoTemplate, trackingService, props);
        SupportService supportService = new SupportService(
                orderRepository, orderService, paymentRepository,
                assignmentRepository, locService, props, new ObjectMapper());

        Order order = new Order();
        order.setId(101L);
        order.setCustomerId(3L);
        order.setStatus(OrderStatus.READY);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);
        order.setReadyAt(Instant.now().minusSeconds(600));

        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderId(101L)).thenReturn(Optional.empty());
        when(assignmentRepository.findByOrderIdAndActiveTrue(101L)).thenReturn(Optional.empty());

        SupportAskRequest req = new SupportAskRequest();
        req.setOrderId(101L);
        req.setQuestion("Why is my order late?");

        SupportAskResponse resp = supportService.ask(req, new AuthenticatedUser(3L, "c@test.com", UserRole.CUSTOMER));
        assertEquals("DATABASE_FALLBACK", resp.getSource());
        assertEquals("RIDER_ASSIGNMENT_DELAY", resp.getDelayReason());
        assertTrue(resp.getAnswer().contains("No rider has been assigned yet"));
    }

    @Test
    void evalActorsRespectsFlagAndReturnsExactStructure()
    {
        AppProperties disabledProps = buildProps(false);
        EvalService disabledService = new EvalService(
                disabledProps, userRepository, sequenceGenerator,
                new BCryptPasswordEncoder(), new JwtService(disabledProps),
                new RiderLocationService(riderLocationRepository, userRepository, orderRepository,
                        mongoTemplate, trackingService, disabledProps));

        EvalActorsRequest req = new EvalActorsRequest();
        req.setRiders(2);
        req.setRestaurants(1);
        req.setCustomers(1);
        req.setNear(new GeoPointDto(18.5204, 73.8567));
        req.setRiderCapacity(2);

        ApiException ex = assertThrows(ApiException.class, () -> disabledService.createActors(req));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());

        AppProperties enabledProps = buildProps(true);
        RiderLocationService locService = new RiderLocationService(
                riderLocationRepository, userRepository, orderRepository,
                mongoTemplate, trackingService, enabledProps);
        EvalService enabledService = new EvalService(
                enabledProps, userRepository, sequenceGenerator,
                new BCryptPasswordEncoder(), new JwtService(enabledProps), locService);

        when(sequenceGenerator.generateSequence("users")).thenReturn(1L, 2L, 3L, 4L);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(riderLocationRepository.save(any(RiderLocation.class))).thenAnswer(inv -> inv.getArgument(0));

        EvalActorsResponse resp = enabledService.createActors(req);
        assertEquals(2, resp.getRiders().size());
        assertEquals(1, resp.getRestaurants().size());
        assertEquals(1, resp.getCustomers().size());
        assertEquals(2, resp.getRiders().get(0).getCapacity());
        assertNotNull(resp.getRiders().get(0).getToken());
        assertNotNull(resp.getRestaurants().get(0).getToken());
        assertNotNull(resp.getCustomers().get(0).getToken());
    }
}
