package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import com.tomato.config.AppProperties;
import com.tomato.dispatch.DispatchService;
import com.tomato.dto.AcceptOfferResponse;
import com.tomato.dto.RiderOffersResponse;
import com.tomato.entity.DispatchJob;
import com.tomato.entity.Order;
import com.tomato.entity.RiderAssignment;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.RiderOffer;
import com.tomato.entity.User;
import com.tomato.enums.OfferStatus;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.DispatchJobRepository;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.RiderOfferRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.tracking.TrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class DispatchServiceTest
{
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private DispatchJobRepository dispatchJobRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RiderOfferRepository riderOfferRepository;
    @Mock
    private RiderLocationService riderLocationService;
    @Mock
    private SequenceGeneratorService sequenceGenerator;
    @Mock
    private TrackingService trackingService;

    private DispatchService dispatchService;

    @BeforeEach
    void setUp()
    {
        AppProperties props = new AppProperties();
        props.getMongodb().setTransactionsEnabled(false);
        props.getDispatch().setOfferTimeoutSeconds(30L);
        props.getDispatch().setSearchRadiusKm(10.0);

        Executor directExecutor = Runnable::run;
        dispatchService = new DispatchService(
                mongoTemplate,
                transactionTemplate,
                dispatchJobRepository,
                orderRepository,
                userRepository,
                riderOfferRepository,
                riderLocationService,
                sequenceGenerator,
                trackingService,
                props,
                directExecutor
        );
    }

    @Test
    void processClaimedJobOffersNearestEligibleRiderAndSkipsFullRider()
    {
        DispatchJob job = new DispatchJob();
        job.setId("job-1");
        job.setOrderId(101L);
        job.setStatus(DispatchService.JOB_PENDING);
        job.setAttemptedRiderIds(List.of());

        Order order = new Order();
        order.setId(101L);
        order.setStatus(OrderStatus.READY);
        order.setRestaurantLocation(new GeoJsonPoint(73.8567, 18.5204));

        RiderLocation fullNearLoc = new RiderLocation();
        fullNearLoc.setRiderId(10L);
        fullNearLoc.setLat(18.5210);
        fullNearLoc.setLng(73.8570);
        fullNearLoc.setOnline(true);
        fullNearLoc.setUpdatedAt(Instant.now());

        RiderLocation eligibleLoc = new RiderLocation();
        eligibleLoc.setRiderId(11L);
        eligibleLoc.setLat(18.5250);
        eligibleLoc.setLng(73.8600);
        eligibleLoc.setOnline(true);
        eligibleLoc.setUpdatedAt(Instant.now());

        GeoResults<RiderLocation> geoResults = new GeoResults<>(List.of(
                new GeoResult<>(fullNearLoc, new Distance(0.5, Metrics.KILOMETERS)),
                new GeoResult<>(eligibleLoc, new Distance(1.2, Metrics.KILOMETERS))
        ));

        User fullRider = new User();
        fullRider.setId(10L);
        fullRider.setRole(UserRole.RIDER);
        fullRider.setRiderCapacity(2);
        fullRider.setActiveAssignmentsCount(2);

        User eligibleRider = new User();
        eligibleRider.setId(11L);
        eligibleRider.setRole(UserRole.RIDER);
        eligibleRider.setRiderCapacity(2);
        eligibleRider.setActiveAssignmentsCount(1);

        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        when(riderLocationService.isRiderOnline(eq(fullNearLoc), any(Instant.class))).thenReturn(true);
        when(riderLocationService.isRiderOnline(eq(eligibleLoc), any(Instant.class))).thenReturn(true);
        when(riderLocationService.findNearbyOnlineRiders(eq(18.5204), eq(73.8567), eq(10.0), any(Instant.class)))
                .thenReturn(geoResults);
        when(userRepository.findByIdInAndRole(List.of(10L, 11L), UserRole.RIDER))
                .thenReturn(List.of(fullRider, eligibleRider));
        when(sequenceGenerator.generateSequence("rider_offers")).thenReturn(55L);
        when(riderOfferRepository.save(any(RiderOffer.class))).thenAnswer(inv -> inv.getArgument(0));

        dispatchService.processClaimedJob(job);

        verify(riderOfferRepository).save(any(RiderOffer.class));
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(DispatchJob.class));
    }

    @Test
    void acceptOfferSucceedsAndPublishesTrackingEvent()
    {
        AuthenticatedUser rider = new AuthenticatedUser(11L, "r11@test.com", UserRole.RIDER);

        RiderOffer claimed = new RiderOffer();
        claimed.setId(55L);
        claimed.setOrderId(101L);
        claimed.setRiderId(11L);
        claimed.setStatus(OfferStatus.ACCEPTED);

        User reservedUser = new User();
        reservedUser.setId(11L);
        reservedUser.setActiveAssignmentsCount(1);

        Order assignedOrder = new Order();
        assignedOrder.setId(101L);
        assignedOrder.setStatus(OrderStatus.READY);
        assignedOrder.setRiderId(11L);

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(RiderOffer.class))).thenReturn(claimed);
        when(mongoTemplate.findAndModify(any(BasicQuery.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(User.class))).thenReturn(reservedUser);
        when(sequenceGenerator.generateSequence("rider_assignments")).thenReturn(77L);
        when(mongoTemplate.insert(any(RiderAssignment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Order.class))).thenReturn(assignedOrder);

        AcceptOfferResponse resp = dispatchService.acceptOffer(11L, 55L, rider);

        assertEquals(77L, resp.getAssignmentId());
        assertEquals(101L, resp.getOrderId());
        assertEquals(11L, resp.getRiderId());
        assertEquals("ASSIGNED", resp.getStatus());
        verify(trackingService).publishOrderEvent(eq(assignedOrder), eq("RIDER_ASSIGNED"), eq(55L), eq("ASSIGNED"), any());
    }

    @Test
    void rejectOfferMarksRejectedAndAdvancesDispatch()
    {
        AuthenticatedUser rider = new AuthenticatedUser(11L, "r11@test.com", UserRole.RIDER);

        RiderOffer rejected = new RiderOffer();
        rejected.setId(55L);
        rejected.setOrderId(101L);
        rejected.setRiderId(11L);
        rejected.setStatus(OfferStatus.REJECTED);

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(RiderOffer.class)))
                .thenReturn(rejected);
        when(orderRepository.findById(101L)).thenReturn(Optional.empty());

        java.util.Map<String, Object> resp = dispatchService.rejectOffer(11L, 55L, rider);
        assertEquals("REJECTED", resp.get("status"));
        assertEquals(55L, resp.get("offer_id"));
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(DispatchJob.class));
    }

    @Test
    void processClaimedJobExcludesOfflineRider()
    {
        DispatchJob job = new DispatchJob();
        job.setId("job-offline");
        job.setOrderId(202L);
        job.setStatus(DispatchService.JOB_PENDING);
        job.setAttemptedRiderIds(List.of());
        job.setAttempts(0);

        Order order = new Order();
        order.setId(202L);
        order.setStatus(OrderStatus.READY);
        order.setRestaurantLocation(new GeoJsonPoint(73.8567, 18.5204));

        RiderLocation offlineLoc = new RiderLocation();
        offlineLoc.setRiderId(20L);
        offlineLoc.setLat(18.5205);
        offlineLoc.setLng(73.8568);
        offlineLoc.setOnline(true);
        offlineLoc.setUpdatedAt(Instant.now().minusSeconds(120));

        GeoResults<RiderLocation> geoResults = new GeoResults<>(List.of(
                new GeoResult<>(offlineLoc, new Distance(0.1, Metrics.KILOMETERS))
        ));

        when(orderRepository.findById(202L)).thenReturn(Optional.of(order));
        when(riderLocationService.findNearbyOnlineRiders(eq(18.5204), eq(73.8567), eq(10.0), any(Instant.class)))
                .thenReturn(geoResults);
        when(riderLocationService.isRiderOnline(eq(offlineLoc), any(Instant.class))).thenReturn(false);

        dispatchService.processClaimedJob(job);

        verify(riderOfferRepository, org.mockito.Mockito.never()).save(any(RiderOffer.class));
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(DispatchJob.class));
    }

    @Test
    void acceptOfferRejectsExpiredOffer()
    {
        AuthenticatedUser rider = new AuthenticatedUser(11L, "r11@test.com", UserRole.RIDER);

        RiderOffer expired = new RiderOffer();
        expired.setId(55L);
        expired.setOrderId(101L);
        expired.setRiderId(11L);
        expired.setStatus(OfferStatus.PENDING);
        expired.setExpiresAt(Instant.now().minusSeconds(5));

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(RiderOffer.class))).thenReturn(null);
        when(riderOfferRepository.findById(55L)).thenReturn(Optional.of(expired));

        ApiException ex = assertThrows(ApiException.class, () -> dispatchService.acceptOffer(11L, 55L, rider));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().toLowerCase().contains("expired"));
    }

    @Test
    void acceptOfferPreventsExceedingRiderCapacity()
    {
        AuthenticatedUser rider = new AuthenticatedUser(11L, "r11@test.com", UserRole.RIDER);

        RiderOffer claimed = new RiderOffer();
        claimed.setId(55L);
        claimed.setOrderId(101L);
        claimed.setRiderId(11L);
        claimed.setStatus(OfferStatus.ACCEPTED);

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(RiderOffer.class))).thenReturn(claimed);
        when(mongoTemplate.findAndModify(any(BasicQuery.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(User.class))).thenReturn(null);

        ApiException ex = assertThrows(ApiException.class, () -> dispatchService.acceptOffer(11L, 55L, rider));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().toLowerCase().contains("capacity"));
    }

    @Test
    void acceptOfferPreventsDoubleAssignmentViaUniqueIndex()
    {
        AuthenticatedUser rider = new AuthenticatedUser(12L, "r12@test.com", UserRole.RIDER);

        RiderOffer claimed = new RiderOffer();
        claimed.setId(56L);
        claimed.setOrderId(101L);
        claimed.setRiderId(12L);
        claimed.setStatus(OfferStatus.ACCEPTED);

        User reservedUser = new User();
        reservedUser.setId(12L);

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(RiderOffer.class))).thenReturn(claimed);
        when(mongoTemplate.findAndModify(any(BasicQuery.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(User.class))).thenReturn(reservedUser);
        when(sequenceGenerator.generateSequence("rider_assignments")).thenReturn(78L);
        when(mongoTemplate.insert(any(RiderAssignment.class)))
                .thenThrow(new DuplicateKeyException("active assignment already exists"));

        ApiException ex = assertThrows(ApiException.class, () -> dispatchService.acceptOffer(12L, 56L, rider));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().toLowerCase().contains("already assigned"));
    }

    @Test
    void getOffersReturnsExactOfferAndOrderIds()
    {
        AuthenticatedUser rider = new AuthenticatedUser(11L, "r11@test.com", UserRole.RIDER);
        RiderOffer offer = new RiderOffer();
        offer.setId(10L);
        offer.setOrderId(101L);
        offer.setRiderId(11L);
        offer.setStatus(OfferStatus.PENDING);
        offer.setExpiresAt(Instant.now().plusSeconds(20));

        when(riderOfferRepository.findByRiderIdAndStatusAndExpiresAtAfter(
                eq(11L), eq(OfferStatus.PENDING), any(Instant.class)))
                .thenReturn(List.of(offer));

        RiderOffersResponse response = dispatchService.getOffersForRider(11L, rider);
        assertEquals(1, response.getOffers().size());
        assertEquals(10L, response.getOffers().get(0).getOfferId());
        assertEquals(101L, response.getOffers().get(0).getOrderId());
    }
}
