import React from 'react';
import type { OrderStatus, PaymentStatus } from '../../types';
import { getOrderStatusBadge, getPaymentStatusBadge } from '../../utils/format';

export const OrderStatusBadge: React.FC<{ status: OrderStatus }> = ({ status }) => (
  <span
    className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold border ${getOrderStatusBadge(
      status
    )}`}
  >
    {status.replace('_', ' ')}
  </span>
);

export const PaymentStatusBadge: React.FC<{ status: PaymentStatus }> = ({ status }) => (
  <span
    className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold border ${getPaymentStatusBadge(
      status
    )}`}
  >
    {status}
  </span>
);
