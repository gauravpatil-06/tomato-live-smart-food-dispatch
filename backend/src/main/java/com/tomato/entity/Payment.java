package com.tomato.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.tomato.enums.PaymentStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Document(collection = "payments")
public class Payment
{
    @Id
    private Long id;

    @Indexed(unique = true)
    private Long orderId;

    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal amount;

    private PaymentStatus status;

    private String eventId;

    private Instant paidAt;

    private Instant createdAt;

    public Payment()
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

    public BigDecimal getAmount()
    {
        return amount;
    }

    public void setAmount(BigDecimal amount)
    {
        this.amount = amount;
    }

    public PaymentStatus getStatus()
    {
        return status;
    }

    public void setStatus(PaymentStatus status)
    {
        this.status = status;
    }

    public String getEventId()
    {
        return eventId;
    }

    public void setEventId(String eventId)
    {
        this.eventId = eventId;
    }

    public Instant getPaidAt()
    {
        return paidAt;
    }

    public void setPaidAt(Instant paidAt)
    {
        this.paidAt = paidAt;
    }

    public Instant getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt)
    {
        this.createdAt = createdAt;
    }
}
