package com.tomato.dto;

import java.time.Instant;

import com.tomato.enums.OrderStatus;

public class TrackingEventDto
{
    private String type;
    private Long orderId;
    private Long riderId;
    private String riderName;
    private Long offerId;
    private OrderStatus status;
    private String dispatchStatus;
    private Double lat;
    private Double lng;
    private Integer etaMinutes;
    private String message;
    private Instant timestamp;

    public TrackingEventDto()
    {
    }

    public String getType()
    {
        return type;
    }

    public void setType(String type)
    {
        this.type = type;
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

    public String getRiderName()
    {
        return riderName;
    }

    public void setRiderName(String riderName)
    {
        this.riderName = riderName;
    }

    public Long getOfferId()
    {
        return offerId;
    }

    public void setOfferId(Long offerId)
    {
        this.offerId = offerId;
    }

    public OrderStatus getStatus()
    {
        return status;
    }

    public void setStatus(OrderStatus status)
    {
        this.status = status;
    }

    public String getDispatchStatus()
    {
        return dispatchStatus;
    }

    public void setDispatchStatus(String dispatchStatus)
    {
        this.dispatchStatus = dispatchStatus;
    }

    public Double getLat()
    {
        return lat;
    }

    public void setLat(Double lat)
    {
        this.lat = lat;
    }

    public Double getLng()
    {
        return lng;
    }

    public void setLng(Double lng)
    {
        this.lng = lng;
    }

    public Integer getEtaMinutes()
    {
        return etaMinutes;
    }

    public void setEtaMinutes(Integer etaMinutes)
    {
        this.etaMinutes = etaMinutes;
    }

    public String getMessage()
    {
        return message;
    }

    public void setMessage(String message)
    {
        this.message = message;
    }

    public Instant getTimestamp()
    {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp)
    {
        this.timestamp = timestamp;
    }
}
