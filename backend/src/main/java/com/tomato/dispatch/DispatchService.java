package com.tomato.dispatch;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.tomato.config.AppProperties;
import com.tomato.dto.AcceptOfferResponse;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.RiderOfferItemDto;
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
import com.tomato.location.GeoUtils;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.DispatchJobRepository;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.RiderOfferRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.tracking.TrackingService;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * MongoDB-backed asynchronous rider dispatch service with strict concurrency guarantees:
 * - Atomic job leasing so multiple workers never double-process a dispatch job
 * - Haversine nearest-first sorting of online eligible riders (<= 60s ping freshness)
 * - 30-second offer expiry with automatic rotation to the next eligible rider
 * - Immediate rotation on explicit rider rejection
 * - Conditional atomic offer acceptance checking status == PENDING and expiresAt > now
 * - Atomic rider capacity reservation (activeAssignmentsCount < riderCapacity)
 * - Partial unique index on rider_assignments(orderId) where active == true
 */
@Service
public class DispatchService
{
    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    public static final String JOB_PENDING = "PENDING";
    public static final String JOB_WAITING_OFFER = "WAITING_OFFER";
    public static final String JOB_ASSIGNED = "ASSIGNED";
    public static final String JOB_EXHAUSTED = "EXHAUSTED";
    public static final String JOB_CANCELLED = "CANCELLED";

    private static final int MAX_EMPTY_RETRY_ATTEMPTS = 12;
    private static final long RETRY_DELAY_SECONDS = 5L;

    private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);

    private final MongoTemplate mongoTemplate;
    private final TransactionTemplate transactionTemplate;
    private final DispatchJobRepository dispatchJobRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final RiderOfferRepository riderOfferRepository;
    private final RiderLocationService riderLocationService;
    private final SequenceGeneratorService sequenceGenerator;
    private final TrackingService trackingService;
    private final AppProperties appProperties;
    private final Executor dispatchExecutor;

    public DispatchService(MongoTemplate mongoTemplate,
                           TransactionTemplate transactionTemplate,
                           DispatchJobRepository dispatchJobRepository,
                           OrderRepository orderRepository,
                           UserRepository userRepository,
                           RiderOfferRepository riderOfferRepository,
                           RiderLocationService riderLocationService,
                           SequenceGeneratorService sequenceGenerator,
                           TrackingService trackingService,
                           AppProperties appProperties,
                           @Qualifier("dispatchExecutor") Executor dispatchExecutor)
    {
        this.mongoTemplate = mongoTemplate;
        this.transactionTemplate = transactionTemplate;
        this.dispatchJobRepository = dispatchJobRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.riderOfferRepository = riderOfferRepository;
        this.riderLocationService = riderLocationService;
        this.sequenceGenerator = sequenceGenerator;
        this.trackingService = trackingService;
        this.appProperties = appProperties;
        this.dispatchExecutor = dispatchExecutor;
    }

    public void enqueueDispatch(Long orderId)
    {
        Instant now = Instant.now();
        Query query = Query.query(Criteria.where("orderId").is(orderId));
        Update update = new Update()
                .setOnInsert("orderId", orderId)
                .setOnInsert("attemptedRiderIds", new ArrayList<Long>())
                .setOnInsert("attempts", 0)
                .setOnInsert("createdAt", now)
                .set("status", JOB_PENDING)
                .set("nextRunAt", now)
                .set("updatedAt", now)
                .unset("lockedBy")
                .unset("lockedUntil");

        mongoTemplate.upsert(query, update, DispatchJob.class);
        dispatchExecutor.execute(() -> processOrderIfDue(orderId));
    }

    /**
     * Safely retries dispatch for an eligible READY order without resetting offer history
     * or allowing duplicate active assignments.
     */
    public void retryDispatchIfEligible(Long orderId)
    {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.READY || order.getRiderId() != null)
        {
            return;
        }
        Instant now = Instant.now();
        Query query = Query.query(Criteria.where("orderId").is(orderId));
        Update update = new Update()
                .setOnInsert("orderId", orderId)
                .setOnInsert("attemptedRiderIds", new ArrayList<Long>())
                .setOnInsert("createdAt", now)
                .set("status", JOB_PENDING)
                .set("attempts", 0)
                .set("nextRunAt", now)
                .set("updatedAt", now)
                .unset("failureReason")
                .unset("lockedBy")
                .unset("lockedUntil");

        mongoTemplate.upsert(query, update, DispatchJob.class);
        dispatchExecutor.execute(() -> processOrderIfDue(orderId));
    }

    public void cancelDispatchForOrder(Long orderId)
    {
        Instant now = Instant.now();
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("orderId").is(orderId)),
                new Update()
                        .set("status", JOB_CANCELLED)
                        .set("updatedAt", now)
                        .unset("lockedBy")
                        .unset("lockedUntil"),
                DispatchJob.class
        );

        mongoTemplate.updateMulti(
                Query.query(Criteria.where("orderId").is(orderId).and("status").is(OfferStatus.PENDING)),
                new Update().set("status", OfferStatus.CANCELLED).set("respondedAt", now),
                RiderOffer.class
        );
    }

    @Scheduled(fixedDelayString = "${app.dispatch.poll-interval-ms:2000}")
    public void pollDueDispatchJobs()
    {
        try
        {
            expireOverdueOffers(Instant.now());

            for (int i = 0; i < 20; i++)
            {
                DispatchJob job = claimNextDueJob(null);
                if (job == null)
                {
                    break;
                }
                dispatchExecutor.execute(() -> processClaimedJob(job));
            }
        }
        catch (Exception ex)
        {
            log.debug("Dispatch poller encountered an error: {}", ex.getMessage());
        }
    }

    public void processOrderIfDue(Long orderId)
    {
        try
        {
            DispatchJob job = claimNextDueJob(orderId);
            if (job != null)
            {
                processClaimedJob(job);
            }
        }
        catch (Exception ex)
        {
            log.error("Error processing dispatch for order {}: {}", orderId, ex.getMessage(), ex);
        }
    }

    private DispatchJob claimNextDueJob(Long specificOrderId)
    {
        Instant now = Instant.now();
        Instant lockUntil = now.plusSeconds(appProperties.getDispatch().getLockDurationSeconds());

        Criteria statusCriteria = Criteria.where("status").in(JOB_PENDING, JOB_WAITING_OFFER);
        Criteria timeCriteria = Criteria.where("nextRunAt").lte(now);
        Criteria lockCriteria = new Criteria().orOperator(
                Criteria.where("lockedUntil").exists(false),
                Criteria.where("lockedUntil").is(null),
                Criteria.where("lockedUntil").lte(now)
        );

        List<Criteria> all = new ArrayList<>();
        all.add(statusCriteria);
        all.add(timeCriteria);
        all.add(lockCriteria);
        if (specificOrderId != null)
        {
            all.add(Criteria.where("orderId").is(specificOrderId));
        }

        Query query = Query.query(new Criteria().andOperator(all.toArray(new Criteria[0])));
        Update update = new Update()
                .set("lockedBy", workerId)
                .set("lockedUntil", lockUntil)
                .set("updatedAt", now);

        return mongoTemplate.findAndModify(
                query,
                update,
                FindAndModifyOptions.options().returnNew(true),
                DispatchJob.class
        );
    }

    public void processClaimedJob(DispatchJob job)
    {
        Instant now = Instant.now();
        try
        {
            Order order = orderRepository.findById(job.getOrderId()).orElse(null);
            if (order == null || order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.DELIVERED)
            {
                updateJobStatus(job.getId(), JOB_CANCELLED, null, null, now);
                return;
            }
            if (order.getRiderId() != null)
            {
                updateJobStatus(job.getId(), JOB_ASSIGNED, null, null, now);
                return;
            }
            if (order.getStatus() != OrderStatus.READY)
            {
                releaseJobLock(job.getId(), JOB_PENDING, now.plusSeconds(RETRY_DELAY_SECONDS), now);
                return;
            }

            if (job.getCurrentOfferId() != null)
            {
                RiderOffer existingOffer = riderOfferRepository.findById(job.getCurrentOfferId()).orElse(null);
                if (existingOffer != null)
                {
                    if (existingOffer.getStatus() == OfferStatus.ACCEPTED)
                    {
                        updateJobStatus(job.getId(), JOB_ASSIGNED, existingOffer.getId(), existingOffer.getExpiresAt(), now);
                        return;
                    }
                    if (existingOffer.getStatus() == OfferStatus.PENDING)
                    {
                        if (existingOffer.getExpiresAt() != null && existingOffer.getExpiresAt().isAfter(now))
                        {
                            releaseJobLock(job.getId(), JOB_WAITING_OFFER, existingOffer.getExpiresAt(), now);
                            return;
                        }
                        RiderOffer expired = mongoTemplate.findAndModify(
                                Query.query(Criteria.where("_id").is(existingOffer.getId())
                                        .and("status").is(OfferStatus.PENDING)),
                                new Update().set("status", OfferStatus.EXPIRED).set("respondedAt", now),
                                FindAndModifyOptions.options().returnNew(true),
                                RiderOffer.class
                        );
                        if (expired != null)
                        {
                            trackingService.publishRiderEvent(expired.getRiderId(), "RIDER_OFFER_EXPIRED",
                                    order.getId(), expired.getId(), "Offer expired after timeout");
                            trackingService.publishOrderEvent(order, "RIDER_OFFER_EXPIRED",
                                    expired.getId(), JOB_PENDING, "Offer expired; searching next rider");
                        }
                        log.info("Offer {} for order {} expired; searching for next rider",
                                existingOffer.getId(), order.getId());
                    }
                }
            }

            GeoJsonPoint origin = resolveOrigin(order);
            if (origin == null)
            {
                log.warn("Order {} has no restaurant or delivery coordinates; marking dispatch EXHAUSTED",
                        order.getId());
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(job.getId())),
                        new Update()
                                .set("status", JOB_EXHAUSTED)
                                .set("failureReason", "MISSING_RESTAURANT_COORDINATES")
                                .set("updatedAt", now)
                                .unset("lockedBy")
                                .unset("lockedUntil"),
                        DispatchJob.class
                );
                trackingService.publishOrderEvent(order, "DISPATCH_FAILED", null, JOB_EXHAUSTED,
                        "Restaurant pickup location is not set yet. Set restaurant coordinates and retry dispatch.");
                return;
            }

            double originLat = origin.getY();
            double originLng = origin.getX();
            double radiusKm = appProperties.getDispatch().getSearchRadiusKm();
            GeoResults<RiderLocation> nearby = riderLocationService.findNearbyOnlineRiders(
                    originLat, originLng, radiusKm, now
            );

            Set<Long> attempted = new HashSet<>(job.getAttemptedRiderIds() != null
                    ? job.getAttemptedRiderIds()
                    : List.of());

            List<CandidateRider> candidates = new ArrayList<>();
            for (GeoResult<RiderLocation> result : nearby.getContent())
            {
                RiderLocation loc = result.getContent();
                Long rId = loc.getRiderId();
                if (rId == null || attempted.contains(rId))
                {
                    continue;
                }
                if (!riderLocationService.isRiderOnline(loc, now))
                {
                    continue;
                }
                double haversineKm = (loc.getLat() == 0.0 && loc.getLng() == 0.0)
                        ? (result.getDistance() != null ? result.getDistance().getValue() : 0.0)
                        : GeoUtils.haversineKm(originLat, originLng, loc.getLat(), loc.getLng());
                candidates.add(new CandidateRider(rId, haversineKm));
            }

            // Explicitly sort eligible candidates nearest-first using exact Haversine distance.
            candidates.sort(Comparator.comparingDouble(CandidateRider::distanceKm));

            if (!candidates.isEmpty())
            {
                List<Long> candidateIds = candidates.stream().map(CandidateRider::riderId).toList();
                Map<Long, User> riderMap = userRepository.findByIdInAndRole(candidateIds, UserRole.RIDER)
                        .stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));

                for (CandidateRider candidate : candidates)
                {
                    User rider = riderMap.get(candidate.riderId());
                    if (rider == null)
                    {
                        continue;
                    }
                    if (rider.getActiveAssignmentsCount() >= rider.getRiderCapacity())
                    {
                        continue;
                    }

                    RiderOffer created = createOffer(order.getId(), candidate.riderId(), candidate.distanceKm(), now);
                    if (created != null)
                    {
                        mongoTemplate.updateFirst(
                                Query.query(Criteria.where("_id").is(job.getId())),
                                new Update()
                                        .set("status", JOB_WAITING_OFFER)
                                        .set("currentOfferId", created.getId())
                                        .set("currentOfferExpiresAt", created.getExpiresAt())
                                        .addToSet("attemptedRiderIds", candidate.riderId())
                                        .set("nextRunAt", created.getExpiresAt())
                                        .set("updatedAt", now)
                                        .unset("lockedBy")
                                        .unset("lockedUntil"),
                                DispatchJob.class
                        );
                        log.info("Created offer {} for order {} -> rider {} (distance={} km, expiresAt={})",
                                created.getId(), order.getId(), candidate.riderId(),
                                String.format("%.2f", candidate.distanceKm()), created.getExpiresAt());

                        trackingService.publishRiderEvent(candidate.riderId(), "RIDER_OFFER_CREATED",
                                order.getId(), created.getId(),
                                "New delivery offer for Order #" + order.getId());
                        trackingService.publishOrderEvent(order, "RIDER_OFFER_CREATED",
                                created.getId(), JOB_WAITING_OFFER,
                                "Waiting for rider #" + candidate.riderId() + " to accept");
                        return;
                    }
                }
            }

            int nextAttempt = job.getAttempts() + 1;
            if (nextAttempt >= MAX_EMPTY_RETRY_ATTEMPTS)
            {
                log.warn("No eligible riders found for order {} after {} attempts; marking EXHAUSTED",
                        order.getId(), nextAttempt);
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(job.getId())),
                        new Update()
                                .set("status", JOB_EXHAUSTED)
                                .set("failureReason", "NO_ELIGIBLE_RIDERS")
                                .set("attempts", nextAttempt)
                                .set("updatedAt", now)
                                .unset("currentOfferId")
                                .unset("currentOfferExpiresAt")
                                .unset("lockedBy")
                                .unset("lockedUntil"),
                        DispatchJob.class
                );
                trackingService.publishOrderEvent(order, "DISPATCH_FAILED", null, JOB_EXHAUSTED,
                        "No rider currently available");
            }
            else
            {
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(job.getId())),
                        new Update()
                                .set("status", JOB_PENDING)
                                .set("attempts", nextAttempt)
                                .set("nextRunAt", now.plusSeconds(RETRY_DELAY_SECONDS))
                                .set("updatedAt", now)
                                .unset("currentOfferId")
                                .unset("currentOfferExpiresAt")
                                .unset("lockedBy")
                                .unset("lockedUntil"),
                        DispatchJob.class
                );
            }
        }
        catch (Exception ex)
        {
            log.error("Failed processing dispatch job {}: {}", job.getId(), ex.getMessage(), ex);
            releaseJobLock(job.getId(), JOB_PENDING, now.plusSeconds(RETRY_DELAY_SECONDS), now);
        }
    }

    public RiderOffersResponse getOffersForRider(Long riderId, AuthenticatedUser actor)
    {
        authorizeRiderAccess(riderId, actor);
        Instant now = Instant.now();

        // Expire overdue pending offers immediately before returning.
        List<RiderOffer> overdue = mongoTemplate.find(
                Query.query(Criteria.where("riderId").is(riderId)
                        .and("status").is(OfferStatus.PENDING)
                        .and("expiresAt").lte(now)),
                RiderOffer.class
        );
        if (!overdue.isEmpty())
        {
            mongoTemplate.updateMulti(
                    Query.query(Criteria.where("riderId").is(riderId)
                            .and("status").is(OfferStatus.PENDING)
                            .and("expiresAt").lte(now)),
                    new Update().set("status", OfferStatus.EXPIRED).set("respondedAt", now),
                    RiderOffer.class
            );
            for (RiderOffer exp : overdue)
            {
                trackingService.publishRiderEvent(riderId, "RIDER_OFFER_EXPIRED",
                        exp.getOrderId(), exp.getId(), "Offer expired");
            }
        }

        List<RiderOffer> pending = riderOfferRepository
                .findByRiderIdAndStatusAndExpiresAtAfter(riderId, OfferStatus.PENDING, now);

        List<RiderOfferItemDto> items = pending.stream()
                .map(this::enrichOfferItem)
                .toList();

        return new RiderOffersResponse(items);
    }

    private RiderOfferItemDto enrichOfferItem(RiderOffer offer)
    {
        RiderOfferItemDto dto = new RiderOfferItemDto(offer.getId(), offer.getOrderId());
        dto.setDistanceKm(Math.round(offer.getDistanceKm() * 100.0) / 100.0);
        dto.setExpiresAt(offer.getExpiresAt());

        orderRepository.findById(offer.getOrderId()).ifPresent(order ->
        {
            dto.setRestaurantId(order.getRestaurantId());
            dto.setDeliveryAddress(order.getDeliveryAddress());
            if (order.getRestaurantLocation() != null)
            {
                dto.setPickupLocation(new GeoPointDto(
                        order.getRestaurantLocation().getY(),
                        order.getRestaurantLocation().getX()));
            }
            if (order.getDeliveryLocation() != null)
            {
                dto.setDeliveryLocation(new GeoPointDto(
                        order.getDeliveryLocation().getY(),
                        order.getDeliveryLocation().getX()));
            }
            if (order.getRestaurantId() != null)
            {
                userRepository.findById(order.getRestaurantId())
                        .map(User::getName)
                        .ifPresent(dto::setRestaurantName);
            }
        });
        return dto;
    }

    public Map<String, Object> rejectOffer(Long riderId, Long offerId, AuthenticatedUser actor)
    {
        authorizeRiderAccess(riderId, actor);
        Instant now = Instant.now();

        RiderOffer rejected = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(offerId)
                        .and("riderId").is(riderId)
                        .and("status").is(OfferStatus.PENDING)),
                new Update()
                        .set("status", OfferStatus.REJECTED)
                        .set("respondedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                RiderOffer.class
        );

        if (rejected == null)
        {
            RiderOffer existing = riderOfferRepository.findById(offerId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Offer not found: " + offerId));
            if (!existing.getRiderId().equals(riderId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN, "Offer does not belong to rider: " + riderId);
            }
            throw new ApiException(HttpStatus.CONFLICT,
                    "Offer cannot be rejected (current status: " + existing.getStatus() + ")");
        }

        // Immediately advance the dispatch job so the next nearest eligible rider gets an offer.
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("orderId").is(rejected.getOrderId())
                        .and("status").is(JOB_WAITING_OFFER)),
                new Update()
                        .set("status", JOB_PENDING)
                        .set("nextRunAt", now)
                        .set("updatedAt", now)
                        .unset("currentOfferId")
                        .unset("currentOfferExpiresAt")
                        .unset("lockedBy")
                        .unset("lockedUntil"),
                DispatchJob.class
        );

        orderRepository.findById(rejected.getOrderId()).ifPresent(order ->
                trackingService.publishOrderEvent(order, "ORDER_STATUS_UPDATE", rejected.getId(),
                        JOB_PENDING, "Rider rejected offer; searching next rider"));

        dispatchExecutor.execute(() -> processOrderIfDue(rejected.getOrderId()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("offer_id", rejected.getId());
        response.put("order_id", rejected.getOrderId());
        response.put("status", "REJECTED");
        response.put("message", "Offer rejected; searching for next nearest eligible rider");
        return response;
    }

    public AcceptOfferResponse acceptOffer(Long riderId, Long offerId, AuthenticatedUser actor)
    {
        authorizeRiderAccess(riderId, actor);

        AcceptResult result;
        if (appProperties.getMongodb().isTransactionsEnabled())
        {
            result = transactionTemplate.execute(status -> executeAtomicAcceptance(riderId, offerId));
        }
        else
        {
            result = executeAcceptanceWithCompensation(riderId, offerId);
        }

        if (result == null)
        {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not complete offer acceptance");
        }

        trackingService.publishOrderEvent(result.order(), "RIDER_ASSIGNED", offerId, JOB_ASSIGNED,
                "Rider Assigned");

        return new AcceptOfferResponse(
                result.assignment().getId(),
                result.offer().getId(),
                result.order().getId(),
                riderId,
                "ASSIGNED",
                result.assignment().getAssignedAt()
        );
    }

    public void releaseAssignmentForOrder(Long orderId, String newAssignmentStatus)
    {
        Instant now = Instant.now();
        RiderAssignment released = mongoTemplate.findAndModify(
                Query.query(Criteria.where("orderId").is(orderId).and("active").is(true)),
                new Update()
                        .set("active", false)
                        .set("status", newAssignmentStatus)
                        .set("completedAt", now),
                FindAndModifyOptions.options().returnNew(false),
                RiderAssignment.class
        );

        if (released != null)
        {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(released.getRiderId())
                            .and("activeAssignmentsCount").gt(0)),
                    new Update().inc("activeAssignmentsCount", -1),
                    User.class
            );
        }
    }

    private AcceptResult executeAtomicAcceptance(Long riderId, Long offerId)
    {
        Instant now = Instant.now();
        RiderOffer offer = claimPendingOffer(riderId, offerId, now);
        reserveRiderCapacity(riderId);
        RiderAssignment assignment = insertActiveAssignment(offer.getOrderId(), riderId, offerId, now);
        Order order = assignRiderToOrder(offer.getOrderId(), riderId, now);
        finalizeOtherOffersAndJob(offer.getOrderId(), offerId, now);
        return new AcceptResult(offer, assignment, order);
    }

    private AcceptResult executeAcceptanceWithCompensation(Long riderId, Long offerId)
    {
        Instant now = Instant.now();
        RiderOffer offer = claimPendingOffer(riderId, offerId, now);
        boolean capacityReserved = false;
        RiderAssignment assignment = null;
        try
        {
            reserveRiderCapacity(riderId);
            capacityReserved = true;
            assignment = insertActiveAssignment(offer.getOrderId(), riderId, offerId, now);
            Order order = assignRiderToOrder(offer.getOrderId(), riderId, now);
            finalizeOtherOffersAndJob(offer.getOrderId(), offerId, now);
            return new AcceptResult(offer, assignment, order);
        }
        catch (RuntimeException ex)
        {
            if (assignment != null)
            {
                mongoTemplate.remove(Query.query(Criteria.where("_id").is(assignment.getId())),
                        RiderAssignment.class);
            }
            if (capacityReserved)
            {
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(riderId).and("activeAssignmentsCount").gt(0)),
                        new Update().inc("activeAssignmentsCount", -1),
                        User.class
                );
            }
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(offerId).and("status").is(OfferStatus.ACCEPTED)),
                    new Update().set("status", OfferStatus.REJECTED).set("respondedAt", now),
                    RiderOffer.class
            );
            throw ex;
        }
    }

    private RiderOffer claimPendingOffer(Long riderId, Long offerId, Instant now)
    {
        Query claimQuery = Query.query(
                Criteria.where("_id").is(offerId)
                        .and("riderId").is(riderId)
                        .and("status").is(OfferStatus.PENDING)
                        .and("expiresAt").gt(now)
        );
        Update claimUpdate = new Update()
                .set("status", OfferStatus.ACCEPTED)
                .set("respondedAt", now);

        RiderOffer claimed = mongoTemplate.findAndModify(
                claimQuery,
                claimUpdate,
                FindAndModifyOptions.options().returnNew(true),
                RiderOffer.class
        );

        if (claimed != null)
        {
            return claimed;
        }

        RiderOffer existing = riderOfferRepository.findById(offerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Offer not found: " + offerId));

        if (!existing.getRiderId().equals(riderId))
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Offer does not belong to rider: " + riderId);
        }
        if (existing.getStatus() == OfferStatus.ACCEPTED)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Offer has already been accepted");
        }
        if (existing.getStatus() == OfferStatus.EXPIRED
                || (existing.getExpiresAt() != null && !existing.getExpiresAt().isAfter(now)))
        {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(offerId).and("status").is(OfferStatus.PENDING)),
                    new Update().set("status", OfferStatus.EXPIRED).set("respondedAt", now),
                    RiderOffer.class
            );
            throw new ApiException(HttpStatus.CONFLICT, "Offer has expired");
        }
        throw new ApiException(HttpStatus.CONFLICT, "Offer is no longer pending (status: " + existing.getStatus() + ")");
    }

    private void reserveRiderCapacity(Long riderId)
    {
        Document filter = new Document("_id", riderId)
                .append("role", UserRole.RIDER.name())
                .append("$expr", new Document("$lt", List.of("$activeAssignmentsCount", "$riderCapacity")));

        BasicQuery query = new BasicQuery(filter);
        Update update = new Update().inc("activeAssignmentsCount", 1);

        User updated = mongoTemplate.findAndModify(
                query,
                update,
                FindAndModifyOptions.options().returnNew(true),
                User.class
        );

        if (updated == null)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Rider has reached maximum delivery capacity");
        }
    }

    private RiderAssignment insertActiveAssignment(Long orderId, Long riderId, Long offerId, Instant now)
    {
        RiderAssignment assignment = new RiderAssignment();
        assignment.setId(sequenceGenerator.generateSequence("rider_assignments"));
        assignment.setOrderId(orderId);
        assignment.setRiderId(riderId);
        assignment.setOfferId(offerId);
        assignment.setActive(true);
        assignment.setStatus("ACTIVE");
        assignment.setAssignedAt(now);

        try
        {
            return mongoTemplate.insert(assignment);
        }
        catch (DuplicateKeyException ex)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Order is already assigned to another rider");
        }
    }

    private Order assignRiderToOrder(Long orderId, Long riderId, Instant now)
    {
        Order updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(orderId)
                        .and("status").is(OrderStatus.READY)
                        .and("riderId").is(null)),
                new Update()
                        .set("riderId", riderId)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                Order.class
        );

        if (updated == null)
        {
            throw new ApiException(HttpStatus.CONFLICT, "Order is no longer available for rider assignment");
        }
        return updated;
    }

    private void finalizeOtherOffersAndJob(Long orderId, Long acceptedOfferId, Instant now)
    {
        mongoTemplate.updateMulti(
                Query.query(Criteria.where("orderId").is(orderId)
                        .and("_id").ne(acceptedOfferId)
                        .and("status").is(OfferStatus.PENDING)),
                new Update().set("status", OfferStatus.CANCELLED).set("respondedAt", now),
                RiderOffer.class
        );

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("orderId").is(orderId)),
                new Update()
                        .set("status", JOB_ASSIGNED)
                        .set("currentOfferId", acceptedOfferId)
                        .set("updatedAt", now)
                        .unset("lockedBy")
                        .unset("lockedUntil"),
                DispatchJob.class
        );
    }

    private RiderOffer createOffer(Long orderId, Long riderId, double distanceKm, Instant now)
    {
        long timeoutSeconds = appProperties.getDispatch().getOfferTimeoutSeconds();
        RiderOffer offer = new RiderOffer();
        offer.setId(sequenceGenerator.generateSequence("rider_offers"));
        offer.setOrderId(orderId);
        offer.setRiderId(riderId);
        offer.setStatus(OfferStatus.PENDING);
        offer.setDistanceKm(distanceKm);
        offer.setCreatedAt(now);
        offer.setExpiresAt(now.plusSeconds(timeoutSeconds));
        try
        {
            return riderOfferRepository.save(offer);
        }
        catch (DuplicateKeyException ex)
        {
            return null;
        }
    }

    private void expireOverdueOffers(Instant now)
    {
        List<RiderOffer> overdue = mongoTemplate.find(
                Query.query(Criteria.where("status").is(OfferStatus.PENDING).and("expiresAt").lte(now)),
                RiderOffer.class
        );
        if (overdue.isEmpty())
        {
            return;
        }
        mongoTemplate.updateMulti(
                Query.query(Criteria.where("status").is(OfferStatus.PENDING).and("expiresAt").lte(now)),
                new Update().set("status", OfferStatus.EXPIRED).set("respondedAt", now),
                RiderOffer.class
        );
        for (RiderOffer exp : overdue)
        {
            trackingService.publishRiderEvent(exp.getRiderId(), "RIDER_OFFER_EXPIRED",
                    exp.getOrderId(), exp.getId(), "Offer expired");
        }
    }

    private void updateJobStatus(String jobId, String status, Long offerId, Instant expiresAt, Instant now)
    {
        Update update = new Update()
                .set("status", status)
                .set("updatedAt", now)
                .unset("lockedBy")
                .unset("lockedUntil");
        if (offerId != null)
        {
            update.set("currentOfferId", offerId);
        }
        if (expiresAt != null)
        {
            update.set("currentOfferExpiresAt", expiresAt);
        }
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(jobId)), update, DispatchJob.class);
    }

    private void releaseJobLock(String jobId, String status, Instant nextRunAt, Instant now)
    {
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(jobId)),
                new Update()
                        .set("status", status)
                        .set("nextRunAt", nextRunAt)
                        .set("updatedAt", now)
                        .unset("lockedBy")
                        .unset("lockedUntil"),
                DispatchJob.class
        );
    }

    private GeoJsonPoint resolveOrigin(Order order)
    {
        if (order.getRestaurantLocation() != null)
        {
            return order.getRestaurantLocation();
        }
        if (order.getRestaurantId() != null)
        {
            User restaurant = userRepository.findById(order.getRestaurantId()).orElse(null);
            if (restaurant != null && restaurant.getDefaultLocation() != null)
            {
                return restaurant.getDefaultLocation();
            }
        }
        return order.getDeliveryLocation();
    }

    private void authorizeRiderAccess(Long riderId, AuthenticatedUser actor)
    {
        if (actor.getRole() == UserRole.ADMIN)
        {
            return;
        }
        if (actor.getRole() != UserRole.RIDER || !actor.getId().equals(riderId))
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Riders can only access their own offers");
        }
    }

    private record CandidateRider(Long riderId, double distanceKm)
    {
    }

    private record AcceptResult(RiderOffer offer, RiderAssignment assignment, Order order)
    {
    }
}
