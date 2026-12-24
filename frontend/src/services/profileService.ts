import { api } from './api';
import type { ProfileResponse, UpdateProfilePayload } from '../types';

export const profileService = {
  async getProfile(): Promise<ProfileResponse> {
    const { data } = await api.get<ProfileResponse>('/api/profile');
    return data;
  },

  async updateProfile(payload: UpdateProfilePayload): Promise<ProfileResponse> {
    const { data } = await api.put<ProfileResponse>('/api/profile', payload);
    return data;
  },

  async uploadAvatar(file: File): Promise<ProfileResponse> {
    const formData = new FormData();
    formData.append('file', file);
    const { data } = await api.post<ProfileResponse>('/api/profile/avatar', formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
    });
    return data;
  },

  async removeAvatar(): Promise<ProfileResponse> {
    const { data } = await api.delete<ProfileResponse>('/api/profile/avatar');
    return data;
  },
};
