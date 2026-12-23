package com.tomato.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * MongoDB-backed dispatch job state machine.
 * Keeps dispatch durable and safe across concurrent worker threads/instances.
 */
@Document(collection = "dispatch_jobs")
@CompoundIndex(name = "idx_dispatch_status_next_run", def = "{'status': 1, 'nextRunAt': 1}")
public class DispatchJob
{
    @Id
    private String id;

    @Indexed(unique = true)
    private Long orderId;

    private String status;

    private List<Long> attemptedRiderIds = new ArrayList<>();

    private Long currentOfferId;

    private Instant currentOfferExpiresAt;

    private String lockedBy;

    private Instant lockedUntil;

    private Instant nextRunAt;

    private int attempts;

    private String failureReason;

    private Instant createdAt;

    private Instant updatedAt;

    public DispatchJob()
    {
    }

    public String getId()
    {
        return id;
    }

    public void setId(String id)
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

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public List<Long> getAttemptedRiderIds()
    {
        return attemptedRiderIds;
    }

    public void setAttemptedRiderIds(List<Long> attemptedRiderIds)
    {
        this.attemptedRiderIds = attemptedRiderIds;
    }

    public Long getCurrentOfferId()
    {
        return currentOfferId;
    }

    public void setCurrentOfferId(Long currentOfferId)
    {
        this.currentOfferId = currentOfferId;
    }

    public Instant getCurrentOfferExpiresAt()
    {
        return currentOfferExpiresAt;
    }

    public void setCurrentOfferExpiresAt(Instant currentOfferExpiresAt)
    {
        this.currentOfferExpiresAt = currentOfferExpiresAt;
    }

    public String getLockedBy()
    {
        return lockedBy;
    }

    public void setLockedBy(String lockedBy)
    {
        this.lockedBy = lockedBy;
    }

    public Instant getLockedUntil()
    {
        return lockedUntil;
    }

    public void setLockedUntil(Instant lockedUntil)
    {
        this.lockedUntil = lockedUntil;
    }

    public Instant getNextRunAt()
    {
        return nextRunAt;
    }

    public void setNextRunAt(Instant nextRunAt)
    {
        this.nextRunAt = nextRunAt;
    }

    public int getAttempts()
    {
        return attempts;
    }

    public void setAttempts(int attempts)
    {
        this.attempts = attempts;
    }

    public String getFailureReason()
    {
        return failureReason;
    }

    public void setFailureReason(String failureReason)
    {
        this.failureReason = failureReason;
    }

    public Instant getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt)
    {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt()
    {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt)
    {
        this.updatedAt = updatedAt;
    }
}
