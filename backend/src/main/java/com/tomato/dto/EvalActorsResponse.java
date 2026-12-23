package com.tomato.dto;

import java.util.List;

public class EvalActorsResponse
{
    private List<RiderActor> riders;
    private List<SimpleActor> restaurants;
    private List<SimpleActor> customers;

    public EvalActorsResponse()
    {
    }

    public EvalActorsResponse(List<RiderActor> riders,
                              List<SimpleActor> restaurants,
                              List<SimpleActor> customers)
    {
        this.riders = riders;
        this.restaurants = restaurants;
        this.customers = customers;
    }

    public List<RiderActor> getRiders()
    {
        return riders;
    }

    public void setRiders(List<RiderActor> riders)
    {
        this.riders = riders;
    }

    public List<SimpleActor> getRestaurants()
    {
        return restaurants;
    }

    public void setRestaurants(List<SimpleActor> restaurants)
    {
        this.restaurants = restaurants;
    }

    public List<SimpleActor> getCustomers()
    {
        return customers;
    }

    public void setCustomers(List<SimpleActor> customers)
    {
        this.customers = customers;
    }

    public static class RiderActor
    {
        private Long id;
        private String token;
        private int capacity;

        public RiderActor()
        {
        }

        public RiderActor(Long id, String token, int capacity)
        {
            this.id = id;
            this.token = token;
            this.capacity = capacity;
        }

        public Long getId()
        {
            return id;
        }

        public void setId(Long id)
        {
            this.id = id;
        }

        public String getToken()
        {
            return token;
        }

        public void setToken(String token)
        {
            this.token = token;
        }

        public int getCapacity()
        {
            return capacity;
        }

        public void setCapacity(int capacity)
        {
            this.capacity = capacity;
        }
    }

    public static class SimpleActor
    {
        private Long id;
        private String token;

        public SimpleActor()
        {
        }

        public SimpleActor(Long id, String token)
        {
            this.id = id;
            this.token = token;
        }

        public Long getId()
        {
            return id;
        }

        public void setId(Long id)
        {
            this.id = id;
        }

        public String getToken()
        {
            return token;
        }

        public void setToken(String token)
        {
            this.token = token;
        }
    }
}
