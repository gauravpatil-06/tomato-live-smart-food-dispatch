package com.tomato.dto;

import java.util.List;

public class RiderOffersResponse
{
    private List<RiderOfferItemDto> offers;

    public RiderOffersResponse()
    {
    }

    public RiderOffersResponse(List<RiderOfferItemDto> offers)
    {
        this.offers = offers;
    }

    public List<RiderOfferItemDto> getOffers()
    {
        return offers;
    }

    public void setOffers(List<RiderOfferItemDto> offers)
    {
        this.offers = offers;
    }
}
