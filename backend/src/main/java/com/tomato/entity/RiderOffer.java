package com.tomato.entity;

import java.time.Instant;

import com.tomato.enums.OfferStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "rider_offers")
@CompoundIndex(name = "idx_unique_order_rider_offer", def = "{'orderId': 1, 'riderId': 1}", unique = true)
@CompoundIndex(name = "idx_rider_status_expires", def = "{'riderId': 1, 'status': 1, 'expiresAt': 1}")
public class RiderOffer
{
    @Id
    private Long id;

    @Indexed
    private Long orderId;

    @Indexed
    private Long riderId;

    private OfferStatus status;

    private double distanceKm;

    private Instant createdAt;

    @Indexed
    private Instant expiresAt;

    private Instant respondedAt;

    public RiderOffer()
    {
    }

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getOrderId()
    {
        return orderId;
    }

    public void setOrderId(Long orderId)
    {
        this.orderId = orderId;
    }

    public Long getRiderId()
    {
        return riderId;
    }

    public void setRiderId(Long riderId)
    {
        this.riderId = riderId;
    }

    public OfferStatus getStatus()
    {
        return status;
    }

    public void setStatus(OfferStatus status)
    {
        this.status = status;
    }

    public double getDistanceKm()
    {
        return distanceKm;
    }

    public void setDistanceKm(double distanceKm)
    {
        this.distanceKm = distanceKm;
    }

    public Instant getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt)
    {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt()
    {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt)
    {
        this.expiresAt = expiresAt;
    }

    public Instant getRespondedAt()
    {
        return respondedAt;
    }

    public void setRespondedAt(Instant respondedAt)
    {
        this.respondedAt = respondedAt;
    }
}
