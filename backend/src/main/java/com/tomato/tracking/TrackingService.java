package com.tomato.tracking;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

import com.tomato.config.AppProperties;
import com.tomato.dto.TrackingEventDto;
import com.tomato.entity.Order;
import com.tomato.entity.RiderLocation;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.location.GeoUtils;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.RiderLocationRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class TrackingService
{
    private static final Logger log = LoggerFactory.getLogger(TrackingService.class);
    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> emittersByOrder =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> emittersByRider =
            new ConcurrentHashMap<>();

    private final OrderRepository orderRepository;
    private final RiderLocationRepository riderLocationRepository;
    private final UserRepository userRepository;
    private final AppProperties appProperties;
    private final Executor trackingExecutor;

    public TrackingService(OrderRepository orderRepository,
                           RiderLocationRepository riderLocationRepository,
                           UserRepository userRepository,
                           AppProperties appProperties,
                           @Qualifier("trackingExecutor") Executor trackingExecutor)
    {
        this.orderRepository = orderRepository;
        this.riderLocationRepository = riderLocationRepository;
        this.userRepository = userRepository;
        this.appProperties = appProperties;
        this.trackingExecutor = trackingExecutor;
    }

    public SseEmitter subscribe(Long orderId, AuthenticatedUser user)
    {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));

        validateTrackingAccess(order, user);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emittersByOrder.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeOrderEmitter(orderId, emitter));
        emitter.onTimeout(() ->
        {
            removeOrderEmitter(orderId, emitter);
            emitter.complete();
        });
        emitter.onError(ex -> removeOrderEmitter(orderId, emitter));

        // Send immediate snapshot so reconnecting clients immediately see the latest state.
        TrackingEventDto snapshot = buildSnapshot(order, "SNAPSHOT");
        sendSingleToOrder(orderId, emitter, snapshot);

        return emitter;
    }

    public SseEmitter subscribeRider(Long riderId, AuthenticatedUser user)
    {
        if (user.getRole() != UserRole.ADMIN)
        {
            if (user.getRole() != UserRole.RIDER || !user.getId().equals(riderId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "You are not authorized to subscribe to this rider's events");
            }
        }

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emittersByRider.computeIfAbsent(riderId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeRiderEmitter(riderId, emitter));
        emitter.onTimeout(() ->
        {
            removeRiderEmitter(riderId, emitter);
            emitter.complete();
        });
        emitter.onError(ex -> removeRiderEmitter(riderId, emitter));

        TrackingEventDto connected = new TrackingEventDto();
        connected.setType("CONNECTED");
        connected.setRiderId(riderId);
        connected.setMessage("Connected to rider live offer stream");
        connected.setTimestamp(Instant.now());
        sendSingleToRider(riderId, emitter, connected);

        return emitter;
    }

    public void publishStatusUpdate(Order order, String eventType)
    {
        publishOrderEvent(order, eventType, null, null, null);
    }

    public void publishOrderEvent(Order order,
                                  String eventType,
                                  Long offerId,
                                  String dispatchStatus,
                                  String message)
    {
        TrackingEventDto event = buildSnapshot(order, eventType);
        event.setOfferId(offerId);
        event.setDispatchStatus(dispatchStatus);
        event.setMessage(message);
        broadcast(order.getId(), event);
    }

    public void publishRiderEvent(Long riderId,
                                  String eventType,
                                  Long orderId,
                                  Long offerId,
                                  String message)
    {
        List<SseEmitter> emitters = emittersByRider.get(riderId);
        if (emitters == null || emitters.isEmpty())
        {
            return;
        }
        TrackingEventDto event = new TrackingEventDto();
        event.setType(eventType);
        event.setRiderId(riderId);
        event.setOrderId(orderId);
        event.setOfferId(offerId);
        event.setMessage(message);
        event.setTimestamp(Instant.now());

        trackingExecutor.execute(() ->
        {
            for (SseEmitter emitter : emitters)
            {
                sendSingleToRider(riderId, emitter, event);
            }
        });
    }

    public void publishLocationUpdate(Order order, RiderLocation location)
    {
        TrackingEventDto event = new TrackingEventDto();
        event.setType("RIDER_LOCATION_UPDATE");
        event.setOrderId(order.getId());
        event.setRiderId(location.getRiderId());
        userRepository.findById(location.getRiderId()).map(User::getName).ifPresent(event::setRiderName);
        event.setStatus(order.getStatus());
        event.setLat(location.getLat());
        event.setLng(location.getLng());
        event.setEtaMinutes(GeoUtils.estimateEtaMinutes(
                order.getStatus(),
                location.getLat(),
                location.getLng(),
                order.getRestaurantLocation(),
                order.getDeliveryLocation(),
                appProperties.getDispatch().getAverageSpeedKmh()
        ));
        event.setTimestamp(location.getUpdatedAt() != null ? location.getUpdatedAt() : Instant.now());
        broadcast(order.getId(), event);
    }

    public TrackingEventDto buildSnapshot(Order order, String eventType)
    {
        TrackingEventDto event = new TrackingEventDto();
        event.setType(eventType);
        event.setOrderId(order.getId());
        event.setRiderId(order.getRiderId());
        event.setStatus(order.getStatus());
        event.setTimestamp(Instant.now());

        if (order.getRiderId() != null)
        {
            userRepository.findById(order.getRiderId()).map(User::getName).ifPresent(event::setRiderName);
            riderLocationRepository.findById(order.getRiderId()).ifPresent(loc ->
            {
                event.setLat(loc.getLat());
                event.setLng(loc.getLng());
                event.setEtaMinutes(GeoUtils.estimateEtaMinutes(
                        order.getStatus(),
                        loc.getLat(),
                        loc.getLng(),
                        order.getRestaurantLocation(),
                        order.getDeliveryLocation(),
                        appProperties.getDispatch().getAverageSpeedKmh()
                ));
            });
        }
        return event;
    }

    public void broadcast(Long orderId, TrackingEventDto event)
    {
        List<SseEmitter> emitters = emittersByOrder.get(orderId);
        if (emitters == null || emitters.isEmpty())
        {
            return;
        }
        trackingExecutor.execute(() ->
        {
            for (SseEmitter emitter : emitters)
            {
                sendSingleToOrder(orderId, emitter, event);
            }
        });
    }

    private void sendSingleToOrder(Long orderId, SseEmitter emitter, TrackingEventDto event)
    {
        try
        {
            emitter.send(SseEmitter.event()
                    .name(event.getType())
                    .data(event));
        }
        catch (IOException | IllegalStateException ex)
        {
            log.debug("Removing disconnected SSE emitter for order {}: {}", orderId, ex.getMessage());
            removeOrderEmitter(orderId, emitter);
        }
    }

    private void sendSingleToRider(Long riderId, SseEmitter emitter, TrackingEventDto event)
    {
        try
        {
            emitter.send(SseEmitter.event()
                    .name(event.getType())
                    .data(event));
        }
        catch (IOException | IllegalStateException ex)
        {
            log.debug("Removing disconnected SSE emitter for rider {}: {}", riderId, ex.getMessage());
            removeRiderEmitter(riderId, emitter);
        }
    }

    private void removeOrderEmitter(Long orderId, SseEmitter emitter)
    {
        List<SseEmitter> list = emittersByOrder.get(orderId);
        if (list != null)
        {
            list.remove(emitter);
            if (list.isEmpty())
            {
                emittersByOrder.remove(orderId, list);
            }
        }
    }

    private void removeRiderEmitter(Long riderId, SseEmitter emitter)
    {
        List<SseEmitter> list = emittersByRider.get(riderId);
        if (list != null)
        {
            list.remove(emitter);
            if (list.isEmpty())
            {
                emittersByRider.remove(riderId, list);
            }
        }
    }

    private void validateTrackingAccess(Order order, AuthenticatedUser user)
    {
        if (user.getRole() == UserRole.ADMIN)
        {
            return;
        }
        if (user.getRole() == UserRole.CUSTOMER && user.getId().equals(order.getCustomerId()))
        {
            return;
        }
        if (user.getRole() == UserRole.RESTAURANT && user.getId().equals(order.getRestaurantId()))
        {
            return;
        }
        if (user.getRole() == UserRole.RIDER && user.getId().equals(order.getRiderId()))
        {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to track this order");
    }
}
