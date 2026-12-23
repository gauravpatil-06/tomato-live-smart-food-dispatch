package com.tomato.dto;

import java.time.Instant;

public class RiderStatusResponse
{
    private Long riderId;
    private boolean online;
    private Double lat;
    private Double lng;
    private Instant lastUpdatedAt;
    private int capacity;
    private int activeAssignmentsCount;

    public RiderStatusResponse()
    {
    }

    public Long getRiderId()
    {
        return riderId;
    }

    public void setRiderId(Long riderId)
    {
        this.riderId = riderId;
    }

    public boolean isOnline()
    {
        return online;
    }

    public void setOnline(boolean online)
    {
        this.online = online;
    }

    public Double getLat()
    {
        return lat;
    }

    public void setLat(Double lat)
    {
        this.lat = lat;
    }

    public Double getLng()
    {
        return lng;
    }

    public void setLng(Double lng)
    {
        this.lng = lng;
    }

    public Instant getLastUpdatedAt()
    {
        return lastUpdatedAt;
    }

    public void setLastUpdatedAt(Instant lastUpdatedAt)
    {
        this.lastUpdatedAt = lastUpdatedAt;
    }

    public int getCapacity()
    {
        return capacity;
    }

    public void setCapacity(int capacity)
    {
        this.capacity = capacity;
    }

    public int getActiveAssignmentsCount()
    {
        return activeAssignmentsCount;
    }

    public void setActiveAssignmentsCount(int activeAssignmentsCount)
    {
        this.activeAssignmentsCount = activeAssignmentsCount;
    }
}
