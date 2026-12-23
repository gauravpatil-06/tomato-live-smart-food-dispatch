package com.tomato.dto;

import java.time.Instant;

public class AcceptOfferResponse
{
    private Long assignmentId;
    private Long offerId;
    private Long orderId;
    private Long riderId;
    private String status;
    private Instant assignedAt;

    public AcceptOfferResponse()
    {
    }

    public AcceptOfferResponse(Long assignmentId,
                               Long offerId,
                               Long orderId,
                               Long riderId,
                               String status,
                               Instant assignedAt)
    {
        this.assignmentId = assignmentId;
        this.offerId = offerId;
        this.orderId = orderId;
        this.riderId = riderId;
        this.status = status;
        this.assignedAt = assignedAt;
    }

    public Long getAssignmentId()
    {
        return assignmentId;
    }

    public void setAssignmentId(Long assignmentId)
    {
        this.assignmentId = assignmentId;
    }

    public Long getOfferId()
    {
        return offerId;
    }

    public void setOfferId(Long offerId)
    {
        this.offerId = offerId;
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
}
