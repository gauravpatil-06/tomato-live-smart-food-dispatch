package com.tomato.dto;

public class PaymentWebhookResponse
{
    private String eventId;
    private Long orderId;
    private String status;
    private String message;

    public PaymentWebhookResponse()
    {
    }

    public PaymentWebhookResponse(String eventId, Long orderId, String status, String message)
    {
        this.eventId = eventId;
        this.orderId = orderId;
        this.status = status;
        this.message = message;
    }

    public String getEventId()
    {
        return eventId;
    }

    public void setEventId(String eventId)
    {
        this.eventId = eventId;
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

    public String getMessage()
    {
        return message;
    }

    public void setMessage(String message)
    {
        this.message = message;
    }
}
