import type { OrderStatus, PaymentStatus } from '../types';

export function formatCurrency(amount: number | null | undefined): string {
  if (amount == null || Number.isNaN(Number(amount))) {
    return '₹0.00';
  }
  return `₹${Number(amount).toFixed(2)}`;
}

export function formatTime(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function getOrderStatusBadge(status: OrderStatus): string {
  switch (status) {
    case 'PLACED':
      return 'bg-slate-100 text-slate-700 border-slate-200';
    case 'ACCEPTED':
      return 'bg-blue-50 text-blue-700 border-blue-200';
    case 'READY':
      return 'bg-amber-50 text-amber-700 border-amber-200';
    case 'PICKED_UP':
      return 'bg-purple-50 text-purple-700 border-purple-200';
    case 'DELIVERED':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'CANCELLED':
      return 'bg-red-50 text-red-700 border-red-200';
  }
}

export function getPaymentStatusBadge(status: PaymentStatus): string {
  switch (status) {
    case 'SUCCEEDED':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'FAILED':
      return 'bg-red-50 text-red-700 border-red-200';
    default:
      return 'bg-amber-50 text-amber-700 border-amber-200';
  }
}

export function extractErrorMessage(err: unknown, fallback = 'Request failed'): string {
  if (typeof err === 'object' && err !== null) {
    const anyErr = err as {
      code?: string;
      response?: { data?: { message?: string } };
      message?: string;
    };
    if (anyErr.response?.data?.message) {
      return anyErr.response.data.message;
    }
    if (anyErr.code === 'ECONNABORTED' || /timeout.*exceeded/i.test(anyErr.message || '')) {
      return 'Server is taking longer to respond. Please try again in a moment.';
    }
    if (anyErr.message) {
      return anyErr.message;
    }
  }
  return fallback;
}

export function generateIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `order-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

/**
 * Formats a rider name for customer-facing and restaurant-facing displays so
 * generic evaluation labels ("Eval Rider 1", "Rider #1") are never surfaced publicly.
 */
export function formatDisplayRiderName(riderName?: string | null): string {
  const cleaned = riderName?.trim() ?? '';
  if (!cleaned) {
    return 'Assigned Delivery Partner';
  }
  if (/^eval\s+rider/i.test(cleaned) || /^rider\s*#?\d*$/i.test(cleaned)) {
    return 'Assigned Delivery Partner';
  }
  return cleaned;
}

/**
 * Formats a restaurant name safely without surfacing generic numeric fallbacks.
 */
export function formatDisplayRestaurantName(restaurantName?: string | null): string {
  const cleaned = restaurantName?.trim() ?? '';
  if (!cleaned || /^eval\s+restaurant/i.test(cleaned)) {
    return 'Partner Restaurant';
  }
  return cleaned;
}
