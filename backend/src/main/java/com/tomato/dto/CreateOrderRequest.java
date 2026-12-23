package com.tomato.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public class CreateOrderRequest
{
    @NotNull(message = "restaurantId is required")
    private Long restaurantId;

    @NotEmpty(message = "Order must contain at least one item")
    @Valid
    private List<OrderItemDto> items;

    @Valid
    private GeoPointDto restaurantLocation;

    @Valid
    private GeoPointDto deliveryLocation;

    private String deliveryAddress;

    public Long getRestaurantId()
    {
        return restaurantId;
    }

    public void setRestaurantId(Long restaurantId)
    {
        this.restaurantId = restaurantId;
    }

    public List<OrderItemDto> getItems()
    {
        return items;
    }

    public void setItems(List<OrderItemDto> items)
    {
        this.items = items;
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
}
