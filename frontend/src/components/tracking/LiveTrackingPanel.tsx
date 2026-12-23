import React, { useEffect, useState } from 'react';
import { Clock, MapPin, Radio, UserCheck } from 'lucide-react';
import { subscribeToOrderTracking } from '../../services/trackingService';
import type { OrderResponse, OrderStatus, TrackingEvent } from '../../types';
import { formatDisplayRiderName, formatTime } from '../../utils/format';
import { OrderStatusBadge, PaymentStatusBadge } from '../common/StatusBadge';
import { OrderTimeline } from '../orders/OrderTimeline';

function getFriendlyStatusMessage(
  status: OrderStatus,
  riderId: number | null,
  dispatchStatus?: string | null
): string {
  switch (status) {
    case 'PLACED':
      return 'Waiting for Restaurant Acceptance';
    case 'ACCEPTED':
      return 'Restaurant Accepted Your Order — Preparing Your Food';
    case 'READY':
      if (riderId) {
        return 'Rider Assigned';
      }
      if (dispatchStatus === 'EXHAUSTED') {
        return 'No rider currently available — please check back shortly';
      }
      return 'Finding Nearby Rider';
    case 'PICKED_UP':
      return 'Order Picked Up';
    case 'DELIVERED':
      return 'Delivered';
    case 'CANCELLED':
      return 'Order Cancelled';
  }
}

export const LiveTrackingPanel: React.FC<{ order: OrderResponse }> = ({ order }) => {
  const [connState, setConnState] = useState<'connecting' | 'live' | 'reconnecting' | 'error'>(
    'connecting'
  );
  const [latestEvent, setLatestEvent] = useState<TrackingEvent | null>(null);

  useEffect(() => {
    setLatestEvent(null);
    const sub = subscribeToOrderTracking(
      order.id,
      (evt) => {
        setLatestEvent(evt);
      },
      (state) => {
        setConnState(state);
      }
    );
    return () => sub.close();
  }, [order.id]);

  const status = latestEvent?.status ?? order.status;
  const riderId = latestEvent?.riderId ?? order.riderId;
  const riderName = latestEvent?.riderName ?? order.riderName;
  const dispatchStatus = latestEvent?.dispatchStatus ?? order.dispatchStatus;
  const lat = latestEvent?.lat ?? null;
  const lng = latestEvent?.lng ?? null;
  const etaMinutes = latestEvent?.etaMinutes ?? order.etaMinutes ?? null;
  const friendlyMessage = getFriendlyStatusMessage(status, riderId, dispatchStatus);

  const badgeStyle =
    connState === 'live'
      ? 'bg-emerald-50 text-[#16A34A] border-emerald-200'
      : connState === 'reconnecting'
      ? 'bg-amber-50 text-[#F59E0B] border-amber-200'
      : connState === 'error'
      ? 'bg-red-50 text-[#B71C1C] border-red-200'
      : 'bg-slate-100 text-[#64748B] border-slate-200';

  return (
    <div className="card p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-base font-bold text-[#172033]">
            Live Tracking — Order #{order.id}
          </h3>
          <p className="text-sm font-semibold text-[#E53935] mt-0.5">{friendlyMessage}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span
            className={`inline-flex items-center gap-1.5 text-xs font-semibold px-2.5 py-1 rounded-full border ${badgeStyle}`}
          >
            <Radio className="w-3.5 h-3.5" />
            {connState === 'live'
              ? 'LIVE'
              : connState === 'reconnecting'
              ? 'Reconnecting'
              : connState === 'error'
              ? 'Disconnected'
              : 'Connecting'}
          </span>
          <OrderStatusBadge status={status} />
          <PaymentStatusBadge status={order.paymentStatus} />
        </div>
      </div>

      <OrderTimeline status={status} />

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-100">
          <div className="flex items-center gap-1.5 text-xs font-medium text-[#64748B]">
            <UserCheck className="w-3.5 h-3.5" />
            Assigned Rider
          </div>
          <p className="text-sm font-bold text-[#172033] mt-1">
            {riderId
              ? formatDisplayRiderName(riderName)
              : dispatchStatus === 'WAITING_OFFER'
              ? 'Finding nearby delivery partner'
              : dispatchStatus === 'EXHAUSTED'
              ? 'No delivery partner available'
              : 'Not assigned yet'}
          </p>
        </div>

        <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-100">
          <div className="flex items-center gap-1.5 text-xs font-medium text-[#64748B]">
            <Clock className="w-3.5 h-3.5" />
            Estimated Delivery Time
          </div>
          <p className="text-sm font-bold text-[#172033] mt-1">
            {etaMinutes != null ? `${etaMinutes} min` : 'Unavailable'}
          </p>
        </div>

        <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-100">
          <div className="flex items-center gap-1.5 text-xs font-medium text-[#64748B]">
            <MapPin className="w-3.5 h-3.5" />
            Rider Live Location
          </div>
          <p className="text-sm font-bold text-[#172033] mt-1">
            {lat != null && lng != null ? `${lat.toFixed(4)}, ${lng.toFixed(4)}` : 'Waiting for GPS'}
          </p>
        </div>
      </div>

      {latestEvent && (
        <p className="text-xs text-[#64748B]">
          Last event: <span className="font-semibold text-[#172033]">{latestEvent.type}</span>
          {latestEvent.message ? ` — ${latestEvent.message}` : ''} at{' '}
          {formatTime(latestEvent.timestamp)}
        </p>
      )}
    </div>
  );
};
