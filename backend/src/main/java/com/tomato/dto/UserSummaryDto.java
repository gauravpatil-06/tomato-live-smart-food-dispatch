package com.tomato.dto;

import com.tomato.enums.UserRole;

public class UserSummaryDto
{
    private Long id;
    private String name;
    private String email;
    private UserRole role;
    private int riderCapacity;
    private String avatarUrl;

    public UserSummaryDto()
    {
    }

    public UserSummaryDto(Long id, String name, String email, UserRole role, int riderCapacity)
    {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.riderCapacity = riderCapacity;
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

    public String getAvatarUrl()
    {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl)
    {
        this.avatarUrl = avatarUrl;
    }
}
