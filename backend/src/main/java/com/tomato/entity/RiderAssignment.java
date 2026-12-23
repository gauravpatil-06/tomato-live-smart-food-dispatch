package com.tomato.entity;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Protected by a partial unique index on {orderId: 1} where {active: true}
 * created in MongoConfig, guaranteeing at most one active rider per order.
 */
@Document(collection = "rider_assignments")
public class RiderAssignment
{
    @Id
    private Long id;

    @Indexed
    private Long orderId;

    @Indexed
    private Long riderId;

    private Long offerId;

    private boolean active;

    private String status;

    private Instant assignedAt;

    private Instant completedAt;

    public RiderAssignment()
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

    public Long getOfferId()
    {
        return offerId;
    }

    public void setOfferId(Long offerId)
    {
        this.offerId = offerId;
    }

    public boolean isActive()
    {
        return active;
    }

    public void setActive(boolean active)
    {
        this.active = active;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public Instant getAssignedAt()
    {
        return assignedAt;
    }

    public void setAssignedAt(Instant assignedAt)
    {
        this.assignedAt = assignedAt;
    }

    public Instant getCompletedAt()
    {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt)
    {
        this.completedAt = completedAt;
    }
}
