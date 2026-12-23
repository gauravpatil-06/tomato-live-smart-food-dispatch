import { api } from './api';
import type { SupportAskResponse } from '../types';

export const supportService = {
  async ask(orderId: number, question: string): Promise<SupportAskResponse> {
    const { data } = await api.post<SupportAskResponse>('/api/support/ask', {
      order_id: orderId,
      question,
    });
    return data;
  },
};
