package com.tomato.entity;

import java.time.Instant;

import com.tomato.enums.UserRole;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "users")
public class User
{
    @Id
    private Long id;

    private String name;

    @Indexed(unique = true)
    private String email;

    private String passwordHash;

    @Indexed
    private UserRole role;

    private int riderCapacity;

    private int activeAssignmentsCount;

    private GeoJsonPoint defaultLocation;

    private String phone;

    private String address;

    private String avatarUrl;

    private String avatarGridFsId;

    private Instant createdAt;

    private Instant updatedAt;

    public User()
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

    public String getPasswordHash()
    {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash)
    {
        this.passwordHash = passwordHash;
    }

    public UserRole getRole()
    {
        return role;
    }

    public void setRole(UserRole role)
    {
        this.role = role;
    }

    public int getRiderCapacity()
    {
        return riderCapacity;
    }

    public void setRiderCapacity(int riderCapacity)
    {
        this.riderCapacity = riderCapacity;
    }

    public int getActiveAssignmentsCount()
    {
        return activeAssignmentsCount;
    }

    public void setActiveAssignmentsCount(int activeAssignmentsCount)
    {
        this.activeAssignmentsCount = activeAssignmentsCount;
    }

    public GeoJsonPoint getDefaultLocation()
    {
        return defaultLocation;
    }

    public void setDefaultLocation(GeoJsonPoint defaultLocation)
    {
        this.defaultLocation = defaultLocation;
    }

    public Instant getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt)
    {
        this.createdAt = createdAt;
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

    public String getAvatarGridFsId()
    {
        return avatarGridFsId;
    }

    public void setAvatarGridFsId(String avatarGridFsId)
    {
        this.avatarGridFsId = avatarGridFsId;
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
