package com.tomato.security;

import java.util.Collection;
import java.util.List;

import com.tomato.enums.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class AuthenticatedUser implements UserDetails
{
    private final Long id;
    private final String email;
    private final UserRole role;

    public AuthenticatedUser(Long id, String email, UserRole role)
    {
        this.id = id;
        this.email = email;
        this.role = role;
    }

    public Long getId()
    {
        return id;
    }

    public String getEmail()
    {
        return email;
    }

    public UserRole getRole()
    {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities()
    {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword()
    {
        return "";
    }

    @Override
    public String getUsername()
    {
        return email;
    }
}
