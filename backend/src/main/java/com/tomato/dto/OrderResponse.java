package com.tomato.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;

public class OrderResponse
{
    private Long id;
    private Long customerId;
    private String customerName;
    private Long restaurantId;
    private String restaurantName;
    private Long riderId;
    private String riderName;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private String dispatchStatus;
    private String dispatchReason;
    private Integer etaMinutes;
    private List<OrderItemDto> items;
    private BigDecimal totalAmount;
    private GeoPointDto restaurantLocation;
    private GeoPointDto deliveryLocation;
    private String deliveryAddress;
    private String cancelReason;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant acceptedAt;
    private Instant readyAt;
    private Instant pickedUpAt;
    private Instant deliveredAt;
    private Instant cancelledAt;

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

    public String getCustomerName()
    {
        return customerName;
    }

    public void setCustomerName(String customerName)
    {
        this.customerName = customerName;
    }

    public Long getRestaurantId()
    {
        return restaurantId;
    }

    public void setRestaurantId(Long restaurantId)
    {
        this.restaurantId = restaurantId;
    }

    public String getRestaurantName()
    {
        return restaurantName;
    }

    public void setRestaurantName(String restaurantName)
    {
        this.restaurantName = restaurantName;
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

    public String getDispatchStatus()
    {
        return dispatchStatus;
    }

    public void setDispatchStatus(String dispatchStatus)
    {
        this.dispatchStatus = dispatchStatus;
    }

    public String getDispatchReason()
    {
        return dispatchReason;
    }

    public void setDispatchReason(String dispatchReason)
    {
        this.dispatchReason = dispatchReason;
    }

    public Integer getEtaMinutes()
    {
        return etaMinutes;
    }

    public void setEtaMinutes(Integer etaMinutes)
    {
        this.etaMinutes = etaMinutes;
    }

    public List<OrderItemDto> getItems()
    {
        return items;
    }

    public void setItems(List<OrderItemDto> items)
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

    public GeoPointDto getRestaurantLocation()
    {
        return restaurantLocation;
    }

    public void setRestaurantLocation(GeoPointDto restaurantLocation)
    {
        this.restaurantLocation = restaurantLocation;
    }

    public GeoPointDto getDeliveryLocation()
    {
        return deliveryLocation;
    }

    public void setDeliveryLocation(GeoPointDto deliveryLocation)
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
