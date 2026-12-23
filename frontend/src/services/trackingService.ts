import { API_BASE_URL, TOKEN_STORAGE_KEY } from './api';
import type { TrackingEvent } from '../types';

export interface TrackingSubscription {
  close: () => void;
}

const ORDER_EVENT_TYPES = [
  'SNAPSHOT',
  'ORDER_STATUS_UPDATE',
  'STATUS_UPDATE',
  'RIDER_OFFER_CREATED',
  'RIDER_OFFER_EXPIRED',
  'RIDER_ASSIGNED',
  'RIDER_LOCATION_UPDATE',
  'LOCATION_UPDATE',
  'DELIVERY_PICKED_UP',
  'DELIVERY_COMPLETED',
  'DISPATCH_FAILED',
];

const RIDER_EVENT_TYPES = ['CONNECTED', 'RIDER_OFFER_CREATED', 'RIDER_OFFER_EXPIRED'];

export function subscribeToOrderTracking(
  orderId: number,
  onEvent: (event: TrackingEvent) => void,
  onStateChange?: (state: 'connecting' | 'live' | 'reconnecting' | 'error') => void
): TrackingSubscription {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY) || '';
  const url = `${API_BASE_URL}/api/orders/${orderId}/track?token=${encodeURIComponent(token)}`;

  onStateChange?.('connecting');
  const source = new EventSource(url);

  source.onopen = () => {
    onStateChange?.('live');
  };

  const handlePayload = (e: MessageEvent) => {
    try {
      const parsed = JSON.parse(e.data) as TrackingEvent;
      onEvent(parsed);
      onStateChange?.('live');
    } catch {
      // Ignore malformed frames
    }
  };

  source.onmessage = handlePayload;
  for (const type of ORDER_EVENT_TYPES) {
    source.addEventListener(type, handlePayload as EventListener);
  }

  source.onerror = () => {
    if (source.readyState === EventSource.CONNECTING) {
      onStateChange?.('reconnecting');
    } else {
      onStateChange?.('error');
    }
  };

  return {
    close: () => {
      source.close();
    },
  };
}

export function subscribeToRiderEvents(
  riderId: number,
  onEvent: (event: TrackingEvent) => void
): TrackingSubscription {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY) || '';
  const url = `${API_BASE_URL}/api/riders/${riderId}/events?token=${encodeURIComponent(token)}`;

  const source = new EventSource(url);
  const handlePayload = (e: MessageEvent) => {
    try {
      const parsed = JSON.parse(e.data) as TrackingEvent;
      onEvent(parsed);
    } catch {
      // Ignore malformed frames
    }
  };

  source.onmessage = handlePayload;
  for (const type of RIDER_EVENT_TYPES) {
    source.addEventListener(type, handlePayload as EventListener);
  }

  return {
    close: () => {
      source.close();
    },
  };
}
