import { api } from './api';
import type { AdminOverviewResponse } from '../types';

export interface HealthResponse {
  status: string;
  service: string;
  timestamp: string;
}

export const adminService = {
  async getOverview(): Promise<AdminOverviewResponse> {
    const { data } = await api.get<AdminOverviewResponse>('/api/admin/overview');
    return data;
  },

  async getHealth(): Promise<HealthResponse> {
    const { data } = await api.get<HealthResponse>('/api/health');
    return data;
  },
};
