package com.tomato.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class RiderOfferItemDto
{
    @JsonProperty("offer_id")
    private Long offerId;

    @JsonProperty("order_id")
    private Long orderId;

    @JsonProperty("restaurant_id")
    private Long restaurantId;

    @JsonProperty("restaurant_name")
    private String restaurantName;

    @JsonProperty("pickup_location")
    private GeoPointDto pickupLocation;

    @JsonProperty("delivery_location")
    private GeoPointDto deliveryLocation;

    @JsonProperty("delivery_address")
    private String deliveryAddress;

    @JsonProperty("distance_km")
    private Double distanceKm;

    @JsonProperty("expires_at")
    private Instant expiresAt;

    public RiderOfferItemDto()
    {
    }

    public RiderOfferItemDto(Long offerId, Long orderId)
    {
        this.offerId = offerId;
        this.orderId = orderId;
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

    public GeoPointDto getPickupLocation()
    {
        return pickupLocation;
    }

    public void setPickupLocation(GeoPointDto pickupLocation)
    {
        this.pickupLocation = pickupLocation;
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

    public Double getDistanceKm()
    {
        return distanceKm;
    }

    public void setDistanceKm(Double distanceKm)
    {
        this.distanceKm = distanceKm;
    }

    public Instant getExpiresAt()
    {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt)
    {
        this.expiresAt = expiresAt;
    }
}
