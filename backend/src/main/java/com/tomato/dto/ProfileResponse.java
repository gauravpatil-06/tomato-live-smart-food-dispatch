package com.tomato.dto;

import java.time.Instant;

import com.tomato.enums.UserRole;

/**
 * Safe authenticated profile representation.
 * Never includes passwordHash, internal storage IDs, or security credentials.
 */
public class ProfileResponse
{
    private Long id;
    private String name;
    private String email;
    private String phone;
    private String address;
    private String avatarUrl;
    private UserRole role;
    private Instant createdAt;
    private Instant updatedAt;
    private boolean avatarStorageConfigured;

    // Role-specific read-only metadata
    private Integer riderCapacity;
    private Integer activeAssignmentsCount;
    private GeoPointDto restaurantLocation;
    private Long menuItemCount;
    private Long totalOrders;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getEmail()
    {
        return email;
    }

    public void setEmail(String email)
    {
        this.email = email;
    }

    public String getPhone()
    {
        return phone;
    }

    public void setPhone(String phone)
    {
        this.phone = phone;
    }

    public String getAddress()
    {
        return address;
    }

    public void setAddress(String address)
    {
        this.address = address;
    }

    public String getAvatarUrl()
    {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl)
    {
        this.avatarUrl = avatarUrl;
    }

    public UserRole getRole()
    {
        return role;
    }

    public void setRole(UserRole role)
    {
        this.role = role;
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

    public boolean isAvatarStorageConfigured()
    {
        return avatarStorageConfigured;
    }

    public void setAvatarStorageConfigured(boolean avatarStorageConfigured)
    {
        this.avatarStorageConfigured = avatarStorageConfigured;
    }

    public Integer getRiderCapacity()
    {
        return riderCapacity;
    }

    public void setRiderCapacity(Integer riderCapacity)
    {
        this.riderCapacity = riderCapacity;
    }

    public Integer getActiveAssignmentsCount()
    {
        return activeAssignmentsCount;
    }

    public void setActiveAssignmentsCount(Integer activeAssignmentsCount)
    {
        this.activeAssignmentsCount = activeAssignmentsCount;
    }

    public GeoPointDto getRestaurantLocation()
    {
        return restaurantLocation;
    }

    public void setRestaurantLocation(GeoPointDto restaurantLocation)
    {
        this.restaurantLocation = restaurantLocation;
    }

    public Long getMenuItemCount()
    {
        return menuItemCount;
    }

    public void setMenuItemCount(Long menuItemCount)
    {
        this.menuItemCount = menuItemCount;
    }

    public Long getTotalOrders()
    {
        return totalOrders;
    }

    public void setTotalOrders(Long totalOrders)
    {
        this.totalOrders = totalOrders;
    }
}
