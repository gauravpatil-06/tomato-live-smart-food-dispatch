package com.tomato.controller;

import java.util.Map;

import com.tomato.dispatch.DispatchService;
import com.tomato.dto.AcceptOfferResponse;
import com.tomato.dto.LocationResponse;
import com.tomato.dto.LocationUpdateRequest;
import com.tomato.dto.RiderOffersResponse;
import com.tomato.dto.RiderStatusResponse;
import com.tomato.location.RiderLocationService;
import com.tomato.security.AuthenticatedUser;
import com.tomato.tracking.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/riders")
@Tag(name = "Riders", description = "Rider location updates, offers, accept/reject, and live SSE events")
public class RiderController
{
    private final RiderLocationService riderLocationService;
    private final DispatchService dispatchService;
    private final TrackingService trackingService;

    public RiderController(RiderLocationService riderLocationService,
                           DispatchService dispatchService,
                           TrackingService trackingService)
    {
        this.riderLocationService = riderLocationService;
        this.dispatchService = dispatchService;
        this.trackingService = trackingService;
    }

    @PostMapping("/{id}/location")
    @Operation(summary = "Update rider latest latitude and longitude")
    public ResponseEntity<LocationResponse> updateLocation(@PathVariable("id") Long riderId,
                                                           @Valid @RequestBody LocationUpdateRequest request,
                                                           @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(riderLocationService.updateLocation(riderId, request, user));
    }

    @GetMapping("/{id}/status")
    @Operation(summary = "Get rider online status, latest coordinates, and capacity")
    public ResponseEntity<RiderStatusResponse> getStatus(@PathVariable("id") Long riderId,
                                                         @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(riderLocationService.getRiderStatus(riderId, user));
    }

    @PostMapping("/{id}/offline")
    @Operation(summary = "Mark the rider offline immediately")
    public ResponseEntity<RiderStatusResponse> markOffline(@PathVariable("id") Long riderId,
                                                           @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(riderLocationService.markOffline(riderId, user));
    }

    @GetMapping("/{id}/offers")
    @Operation(summary = "List valid pending dispatch offers for the rider")
    public ResponseEntity<RiderOffersResponse> getOffers(@PathVariable("id") Long riderId,
                                                         @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(dispatchService.getOffersForRider(riderId, user));
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time SSE delivery offer events for this rider")
    public SseEmitter streamRiderEvents(@PathVariable("id") Long riderId,
                                        @AuthenticationPrincipal AuthenticatedUser user)
    {
        return trackingService.subscribeRider(riderId, user);
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    @Operation(summary = "Atomically accept a pending dispatch offer")
    public ResponseEntity<AcceptOfferResponse> acceptOffer(@PathVariable("id") Long riderId,
                                                           @PathVariable("offerId") Long offerId,
                                                           @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(dispatchService.acceptOffer(riderId, offerId, user));
    }

    @PostMapping("/{id}/offers/{offerId}/reject")
    @Operation(summary = "Reject a pending dispatch offer and offer to the next nearest rider")
    public ResponseEntity<Map<String, Object>> rejectOffer(@PathVariable("id") Long riderId,
                                                           @PathVariable("offerId") Long offerId,
                                                           @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(dispatchService.rejectOffer(riderId, offerId, user));
    }
}
