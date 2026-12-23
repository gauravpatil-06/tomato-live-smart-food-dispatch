package com.tomato.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Document(collection = "payment_webhook_events")
public class PaymentWebhookEvent
{
    @Id
    private String eventId;

    private String eventType;

    @Indexed
    private Long orderId;

    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal amount;

    private String status;

    private long signatureTimestamp;

    private Instant receivedAt;

    public PaymentWebhookEvent()
    {
    }

    public String getEventId()
    {
        return eventId;
    }

    public void setEventId(String eventId)
    {
        this.eventId = eventId;
    }

    public String getEventType()
    {
        return eventType;
    }

    public void setEventType(String eventType)
    {
        this.eventType = eventType;
    }

    public Long getOrderId()
    {
        return orderId;
    }

    public void setOrderId(Long orderId)
    {
        this.orderId = orderId;
    }

    public BigDecimal getAmount()
    {
        return amount;
    }

    public void setAmount(BigDecimal amount)
    {
        this.amount = amount;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public long getSignatureTimestamp()
    {
        return signatureTimestamp;
    }

    public void setSignatureTimestamp(long signatureTimestamp)
    {
        this.signatureTimestamp = signatureTimestamp;
    }

    public Instant getReceivedAt()
    {
        return receivedAt;
    }

    public void setReceivedAt(Instant receivedAt)
    {
        this.receivedAt = receivedAt;
    }
}
