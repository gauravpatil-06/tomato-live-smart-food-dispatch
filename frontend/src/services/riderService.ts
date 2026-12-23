import { api } from './api';
import type {
  AcceptOfferResponse,
  LocationResponse,
  RiderOffersResponse,
  RiderStatusResponse,
} from '../types';

export const riderService = {
  async updateLocation(riderId: number, lat: number, lng: number): Promise<LocationResponse> {
    const { data } = await api.post<LocationResponse>(`/api/riders/${riderId}/location`, {
      lat,
      lng,
    });
    return data;
  },

  async getStatus(riderId: number): Promise<RiderStatusResponse> {
    const { data } = await api.get<RiderStatusResponse>(`/api/riders/${riderId}/status`);
    return data;
  },

  async getOffers(riderId: number): Promise<RiderOffersResponse> {
    const { data } = await api.get<RiderOffersResponse>(`/api/riders/${riderId}/offers`);
    return data;
  },

  async acceptOffer(riderId: number, offerId: number): Promise<AcceptOfferResponse> {
    const { data } = await api.post<AcceptOfferResponse>(
      `/api/riders/${riderId}/offers/${offerId}/accept`
    );
    return data;
  },

  async rejectOffer(
    riderId: number,
    offerId: number
  ): Promise<{ offer_id: number; order_id: number; status: string; message: string }> {
    const { data } = await api.post<{
      offer_id: number;
      order_id: number;
      status: string;
      message: string;
    }>(`/api/riders/${riderId}/offers/${offerId}/reject`);
    return data;
  },

  async markOffline(riderId: number): Promise<RiderStatusResponse> {
    const { data } = await api.post<RiderStatusResponse>(`/api/riders/${riderId}/offline`);
    return data;
  },
};
