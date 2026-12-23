package com.tomato.dto;

import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;

public class SupportAskResponse
{
    private Long orderId;
    private OrderStatus orderStatus;
    private PaymentStatus paymentStatus;
    private Long riderId;
    private GeoPointDto riderLocation;
    private Integer etaMinutes;
    private String delayReason;
    private String answer;
    private String source;

    public Long getOrderId()
    {
        return orderId;
    }

    public void setOrderId(Long orderId)
    {
        this.orderId = orderId;
    }

    public OrderStatus getOrderStatus()
    {
        return orderStatus;
    }

    public void setOrderStatus(OrderStatus orderStatus)
    {
        this.orderStatus = orderStatus;
    }

    public PaymentStatus getPaymentStatus()
    {
        return paymentStatus;
    }

    public void setPaymentStatus(PaymentStatus paymentStatus)
    {
        this.paymentStatus = paymentStatus;
    }

    public Long getRiderId()
    {
        return riderId;
    }

    public void setRiderId(Long riderId)
    {
        this.riderId = riderId;
    }

    public GeoPointDto getRiderLocation()
    {
        return riderLocation;
    }

    public void setRiderLocation(GeoPointDto riderLocation)
    {
        this.riderLocation = riderLocation;
    }

    public Integer getEtaMinutes()
    {
        return etaMinutes;
    }

    public void setEtaMinutes(Integer etaMinutes)
    {
        this.etaMinutes = etaMinutes;
    }

    public String getDelayReason()
    {
        return delayReason;
    }

    public void setDelayReason(String delayReason)
    {
        this.delayReason = delayReason;
    }

    public String getAnswer()
    {
        return answer;
    }

    public void setAnswer(String answer)
    {
        this.answer = answer;
    }

    public String getSource()
    {
        return source;
    }

    public void setSource(String source)
    {
        this.source = source;
    }
}
