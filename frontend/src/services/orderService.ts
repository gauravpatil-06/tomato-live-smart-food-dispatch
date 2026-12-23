import { api } from './api';
import type {
  CreateOrderPayload,
  MenuItemDto,
  OrderResponse,
  OrderStatus,
  RestaurantDto,
} from '../types';

export const orderService = {
  async listOrders(): Promise<OrderResponse[]> {
    const { data } = await api.get<OrderResponse[]>('/api/orders');
    return data;
  },

  async getOrder(orderId: number): Promise<OrderResponse> {
    const { data } = await api.get<OrderResponse>(`/api/orders/${orderId}`);
    return data;
  },

  async createOrder(
    payload: CreateOrderPayload,
    idempotencyKey: string
  ): Promise<OrderResponse> {
    const { data } = await api.post<OrderResponse>('/api/orders', payload, {
      headers: {
        'Idempotency-Key': idempotencyKey,
      },
    });
    return data;
  },

  async updateStatus(
    orderId: number,
    status: OrderStatus,
    reason?: string
  ): Promise<OrderResponse> {
    const { data } = await api.post<OrderResponse>(`/api/orders/${orderId}/status`, {
      status,
      reason,
    });
    return data;
  },

  async payOrder(orderId: number): Promise<{ eventId: string; orderId: number; status: string; message: string }> {
    const { data } = await api.post<{
      eventId: string;
      orderId: number;
      status: string;
      message: string;
    }>(`/api/orders/${orderId}/pay`);
    return data;
  },

  async listRestaurants(): Promise<RestaurantDto[]> {
    const { data } = await api.get<RestaurantDto[]>('/api/restaurants');
    return data;
  },

  async listPublicRestaurants(): Promise<RestaurantDto[]> {
    const { data } = await api.get<RestaurantDto[]>('/api/restaurants/public');
    return data;
  },

  async getRestaurantMenu(restaurantId: number): Promise<MenuItemDto[]> {
    const { data } = await api.get<MenuItemDto[]>(`/api/restaurants/${restaurantId}/menu`);
    return data;
  },

  async addMenuItem(payload: MenuItemDto): Promise<MenuItemDto> {
    const { data } = await api.post<MenuItemDto>('/api/restaurants/menu', payload);
    return data;
  },

  async updateRestaurantLocation(
    restaurantId: number,
    lat: number,
    lng: number
  ): Promise<{ lat: number; lng: number }> {
    const { data } = await api.post<{ lat: number; lng: number }>(
      `/api/restaurants/${restaurantId}/location`,
      { lat, lng }
    );
    return data;
  },

  async retryDispatch(orderId: number): Promise<OrderResponse> {
    const { data } = await api.post<OrderResponse>(`/api/orders/${orderId}/dispatch/retry`);
    return data;
  },
};
