package com.tomato.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class EvalActorsRequest
{
    @Min(value = 0, message = "riders cannot be negative")
    @Max(value = 50, message = "riders cannot exceed 50")
    private int riders;

    @Min(value = 0, message = "restaurants cannot be negative")
    @Max(value = 50, message = "restaurants cannot exceed 50")
    private int restaurants;

    @Min(value = 0, message = "customers cannot be negative")
    @Max(value = 50, message = "customers cannot exceed 50")
    private int customers;

    @NotNull(message = "near coordinates are required")
    @Valid
    private GeoPointDto near;

    @JsonProperty("rider_capacity")
    @Min(value = 1, message = "rider_capacity must be at least 1")
    @Max(value = 20, message = "rider_capacity cannot exceed 20")
    private int riderCapacity = 2;

    public int getRiders()
    {
        return riders;
    }

    public void setRiders(int riders)
    {
        this.riders = riders;
    }

    public int getRestaurants()
    {
        return restaurants;
    }

    public void setRestaurants(int restaurants)
    {
        this.restaurants = restaurants;
    }

    public int getCustomers()
    {
        return customers;
    }

    public void setCustomers(int customers)
    {
        this.customers = customers;
    }

    public GeoPointDto getNear()
    {
        return near;
    }

    public void setNear(GeoPointDto near)
    {
        this.near = near;
    }

    public int getRiderCapacity()
    {
        return riderCapacity;
    }

    public void setRiderCapacity(int riderCapacity)
    {
        this.riderCapacity = riderCapacity;
    }
}
