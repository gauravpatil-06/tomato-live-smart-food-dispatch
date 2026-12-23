package com.tomato.location;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.tomato.config.AppProperties;
import com.tomato.dto.LocationResponse;
import com.tomato.dto.LocationUpdateRequest;
import com.tomato.dto.RiderStatusResponse;
import com.tomato.entity.Order;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.User;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.RiderLocationRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.tracking.TrackingService;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.NearQuery;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class RiderLocationService
{
    private static final List<OrderStatus> ACTIVE_TRACKING_STATUSES =
            List.of(OrderStatus.READY, OrderStatus.PICKED_UP);

    private final RiderLocationRepository riderLocationRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final MongoTemplate mongoTemplate;
    private final TrackingService trackingService;
    private final AppProperties appProperties;

    public RiderLocationService(RiderLocationRepository riderLocationRepository,
                                UserRepository userRepository,
                                OrderRepository orderRepository,
                                MongoTemplate mongoTemplate,
                                TrackingService trackingService,
                                AppProperties appProperties)
    {
        this.riderLocationRepository = riderLocationRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.mongoTemplate = mongoTemplate;
        this.trackingService = trackingService;
        this.appProperties = appProperties;
    }

    public LocationResponse updateLocation(Long riderId, LocationUpdateRequest request, AuthenticatedUser actor)
    {
        if (actor.getRole() != UserRole.ADMIN)
        {
            if (actor.getRole() != UserRole.RIDER || !actor.getId().equals(riderId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN, "Riders can only update their own location");
            }
        }

        User rider = userRepository.findById(riderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rider not found: " + riderId));
        if (rider.getRole() != UserRole.RIDER)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not a rider: " + riderId);
        }

        Instant now = Instant.now();
        RiderLocation location = upsertLocationInternal(riderId, request.getLat(), request.getLng(), now);

        // Broadcast updated coordinates & ETA to customers tracking any active order assigned to this rider.
        List<Order> activeOrders = orderRepository.findByRiderIdAndStatusIn(riderId, ACTIVE_TRACKING_STATUSES);
        for (Order order : activeOrders)
        {
            trackingService.publishLocationUpdate(order, location);
        }

        return new LocationResponse(
                location.getRiderId(),
                location.getLat(),
                location.getLng(),
                true,
                location.getUpdatedAt()
        );
    }

    public RiderLocation upsertLocationInternal(Long riderId, double lat, double lng, Instant now)
    {
        RiderLocation location = new RiderLocation();
        location.setRiderId(riderId);
        // GeoJsonPoint takes (x = longitude, y = latitude).
        location.setLocation(new GeoJsonPoint(lng, lat));
        location.setLat(lat);
        location.setLng(lng);
        location.setOnline(true);
        location.setUpdatedAt(now);
        return riderLocationRepository.save(location);
    }

    public boolean isRiderOnline(RiderLocation location, Instant now)
    {
        if (location == null || !location.isOnline() || location.getUpdatedAt() == null)
        {
            return false;
        }
        long offlineThreshold = appProperties.getDispatch().getRiderOfflineSeconds();
        return Duration.between(location.getUpdatedAt(), now).getSeconds() <= offlineThreshold;
    }

    public Optional<RiderLocation> findLatestLocation(Long riderId)
    {
        return riderLocationRepository.findById(riderId);
    }

    public RiderStatusResponse getRiderStatus(Long riderId, AuthenticatedUser actor)
    {
        if (actor.getRole() != UserRole.ADMIN)
        {
            if (actor.getRole() != UserRole.RIDER || !actor.getId().equals(riderId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN, "Riders can only view their own status");
            }
        }
        User rider = userRepository.findById(riderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rider not found: " + riderId));
        RiderLocation loc = riderLocationRepository.findById(riderId).orElse(null);
        boolean online = isRiderOnline(loc, Instant.now());

        RiderStatusResponse response = new RiderStatusResponse();
        response.setRiderId(rider.getId());
        response.setOnline(online);
        response.setCapacity(rider.getRiderCapacity());
        response.setActiveAssignmentsCount(rider.getActiveAssignmentsCount());
        if (loc != null)
        {
            response.setLat(loc.getLat());
            response.setLng(loc.getLng());
            response.setLastUpdatedAt(loc.getUpdatedAt());
        }
        return response;
    }

    public RiderStatusResponse markOffline(Long riderId, AuthenticatedUser actor)
    {
        if (actor.getRole() != UserRole.ADMIN)
        {
            if (actor.getRole() != UserRole.RIDER || !actor.getId().equals(riderId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN, "Riders can only update their own availability");
            }
        }
        User rider = userRepository.findById(riderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rider not found: " + riderId));
        RiderLocation loc = riderLocationRepository.findById(riderId).orElse(null);
        if (loc != null)
        {
            loc.setOnline(false);
            riderLocationRepository.save(loc);
        }

        RiderStatusResponse response = new RiderStatusResponse();
        response.setRiderId(rider.getId());
        response.setOnline(false);
        response.setCapacity(rider.getRiderCapacity());
        response.setActiveAssignmentsCount(rider.getActiveAssignmentsCount());
        if (loc != null)
        {
            response.setLat(loc.getLat());
            response.setLng(loc.getLng());
            response.setLastUpdatedAt(loc.getUpdatedAt());
        }
        return response;
    }

    /**
     * Queries MongoDB 2dsphere index for online riders within radius, sorted nearest-first.
     */
    public GeoResults<RiderLocation> findNearbyOnlineRiders(double lat, double lng, double radiusKm, Instant now)
    {
        long offlineThreshold = appProperties.getDispatch().getRiderOfflineSeconds();
        Instant cutoff = now.minusSeconds(offlineThreshold);

        Query filterQuery = Query.query(
                Criteria.where("online").is(true)
                        .and("updatedAt").gte(cutoff)
        );

        NearQuery nearQuery = NearQuery.near(new Point(lng, lat))
                .maxDistance(new Distance(radiusKm, Metrics.KILOMETERS))
                .spherical(true)
                .query(filterQuery)
                .inKilometers();

        return mongoTemplate.geoNear(nearQuery, RiderLocation.class);
    }
}
