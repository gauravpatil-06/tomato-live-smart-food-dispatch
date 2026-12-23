package com.tomato.dto;

import java.time.Instant;

public class LocationResponse
{
    private Long riderId;
    private double lat;
    private double lng;
    private boolean online;
    private Instant updatedAt;

    public LocationResponse()
    {
    }

    public LocationResponse(Long riderId, double lat, double lng, boolean online, Instant updatedAt)
    {
        this.riderId = riderId;
        this.lat = lat;
        this.lng = lng;
        this.online = online;
        this.updatedAt = updatedAt;
    }

    public Long getRiderId()
    {
        return riderId;
    }

    public void setRiderId(Long riderId)
    {
        this.riderId = riderId;
    }

    public double getLat()
    {
        return lat;
    }

    public void setLat(double lat)
    {
        this.lat = lat;
    }

    public double getLng()
    {
        return lng;
    }

    public void setLng(double lng)
    {
        this.lng = lng;
    }

    public boolean isOnline()
    {
        return online;
    }

    public void setOnline(boolean online)
    {
        this.online = online;
    }

    public Instant getUpdatedAt()
    {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt)
    {
        this.updatedAt = updatedAt;
    }
}
