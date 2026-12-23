package com.tomato.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Document(collection = "orders")
public class Order
{
    @Id
    private Long id;

    @Indexed
    private Long customerId;

    @Indexed
    private Long restaurantId;

    @Indexed
    private Long riderId;

    @Indexed
    private OrderStatus status;

    private PaymentStatus paymentStatus;

    private List<OrderItem> items = new ArrayList<>();

    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal totalAmount;

    private GeoJsonPoint restaurantLocation;

    private GeoJsonPoint deliveryLocation;

    private String deliveryAddress;

    private String idempotencyKey;

    private String cancelReason;

    @Indexed
    private Instant createdAt;
    private Instant updatedAt;
    private Instant acceptedAt;
    private Instant readyAt;
    private Instant pickedUpAt;
    private Instant deliveredAt;
    private Instant cancelledAt;

    public Order()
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

    public Long getCustomerId()
    {
        return customerId;
    }

    public void setCustomerId(Long customerId)
    {
        this.customerId = customerId;
    }

    public Long getRestaurantId()
    {
        return restaurantId;
    }

    public void setRestaurantId(Long restaurantId)
    {
        this.restaurantId = restaurantId;
    }

    public Long getRiderId()
    {
        return riderId;
    }

    public void setRiderId(Long riderId)
    {
        this.riderId = riderId;
    }

    public OrderStatus getStatus()
    {
        return status;
    }

    public void setStatus(OrderStatus status)
    {
        this.status = status;
    }

    public PaymentStatus getPaymentStatus()
    {
        return paymentStatus;
    }

    public void setPaymentStatus(PaymentStatus paymentStatus)
    {
        this.paymentStatus = paymentStatus;
    }

    public List<OrderItem> getItems()
    {
        return items;
    }

    public void setItems(List<OrderItem> items)
    {
        this.items = items;
    }

    public BigDecimal getTotalAmount()
    {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount)
    {
        this.totalAmount = totalAmount;
    }

    public GeoJsonPoint getRestaurantLocation()
    {
        return restaurantLocation;
    }

    public void setRestaurantLocation(GeoJsonPoint restaurantLocation)
    {
        this.restaurantLocation = restaurantLocation;
    }

    public GeoJsonPoint getDeliveryLocation()
    {
        return deliveryLocation;
    }

    public void setDeliveryLocation(GeoJsonPoint deliveryLocation)
    {
        this.deliveryLocation = deliveryLocation;
    }

    public String getDeliveryAddress()
    {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress)
    {
        this.deliveryAddress = deliveryAddress;
    }

    public String getIdempotencyKey()
    {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey)
    {
        this.idempotencyKey = idempotencyKey;
    }

    public String getCancelReason()
    {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason)
    {
        this.cancelReason = cancelReason;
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

    public Instant getAcceptedAt()
    {
        return acceptedAt;
    }

    public void setAcceptedAt(Instant acceptedAt)
    {
        this.acceptedAt = acceptedAt;
    }

    public Instant getReadyAt()
    {
        return readyAt;
    }

    public void setReadyAt(Instant readyAt)
    {
        this.readyAt = readyAt;
    }

    public Instant getPickedUpAt()
    {
        return pickedUpAt;
    }

    public void setPickedUpAt(Instant pickedUpAt)
    {
        this.pickedUpAt = pickedUpAt;
    }

    public Instant getDeliveredAt()
    {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt)
    {
        this.deliveredAt = deliveredAt;
    }

    public Instant getCancelledAt()
    {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt)
    {
        this.cancelledAt = cancelledAt;
    }
}
