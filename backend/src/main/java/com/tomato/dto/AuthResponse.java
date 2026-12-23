package com.tomato.dto;

public class AuthResponse
{
    private String token;
    private String tokenType = "Bearer";
    private long expiresInMs;
    private UserSummaryDto user;

    public AuthResponse()
    {
    }

    public AuthResponse(String token, long expiresInMs, UserSummaryDto user)
    {
        this.token = token;
        this.expiresInMs = expiresInMs;
        this.user = user;
    }

    public String getToken()
    {
        return token;
    }

    public void setToken(String token)
    {
        this.token = token;
    }

    public String getTokenType()
    {
        return tokenType;
    }

    public void setTokenType(String tokenType)
    {
        this.tokenType = tokenType;
    }

    public long getExpiresInMs()
    {
        return expiresInMs;
    }

    public void setExpiresInMs(long expiresInMs)
    {
        this.expiresInMs = expiresInMs;
    }

    public UserSummaryDto getUser()
    {
        return user;
    }

    public void setUser(UserSummaryDto user)
    {
        this.user = user;
    }
}
