import { api } from './api';
import type { AuthResponse, UserRole, UserSummary } from '../types';

export interface SignupPayload {
  name: string;
  email: string;
  password: string;
  role: Exclude<UserRole, 'ADMIN'>;
  riderCapacity?: number;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export const authService = {
  async signup(payload: SignupPayload): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/api/auth/signup', payload);
    return data;
  },

  async login(payload: LoginPayload): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/api/auth/login', payload);
    return data;
  },

  async me(): Promise<UserSummary> {
    const { data } = await api.get<UserSummary>('/api/auth/me');
    return data;
  },
};
