import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bell,
  CheckCircle2,
  Clock,
  Gauge,
  IndianRupee,
  LayoutDashboard,
  MapPin,
  Navigation,
  Power,
  RefreshCw,
  Truck,
  User,
} from 'lucide-react';
import { ProfilePage } from '../profile/ProfilePage';
import { toast } from 'sonner';
import { StatCard } from '../../components/common/StatCard';
import { OrderStatusBadge } from '../../components/common/StatusBadge';
import { EmptyState } from '../../components/common/UiFeedback';
import { DashboardLayout, type NavItem } from '../../components/layout/DashboardLayout';
import { useAuth } from '../../context/AuthContext';
import { orderService } from '../../services/orderService';
import { riderService } from '../../services/riderService';
import { subscribeToRiderEvents } from '../../services/trackingService';
import type { OrderResponse, RiderOfferItem, RiderStatusResponse } from '../../types';
import {
  extractErrorMessage,
  formatCurrency,
  formatDisplayRestaurantName,
  formatTime,
} from '../../utils/format';

const NAV_ITEMS: NavItem[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'offers', label: 'Delivery Offers', icon: Bell },
  { id: 'deliveries', label: 'Deliveries', icon: Truck },
  { id: 'profile', label: 'Profile', icon: User },
];

export const RiderDashboard: React.FC = () => {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [status, setStatus] = useState<RiderStatusResponse | null>(null);
  const [offers, setOffers] = useState<RiderOfferItem[]>([]);
  const [orders, setOrders] = useState<OrderResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [sharingLocation, setSharingLocation] = useState(false);
  const [geoError, setGeoError] = useState<string | null>(null);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const intervalRef = useRef<number | null>(null);
  const sharingRef = useRef<boolean>(false);
  const gpsEpochRef = useRef<number>(0);

  const loadData = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    try {
      const [statusData, offersData, ordersData] = await Promise.all([
        riderService.getStatus(user.id),
        riderService.getOffers(user.id),
        orderService.listOrders(),
      ]);
      setStatus(statusData);
      setOffers(offersData.offers);
      setOrders(ordersData);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to load rider data'));
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    loadData();
    const poll = window.setInterval(loadData, 5000);
    const ticker = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => {
      window.clearInterval(poll);
      window.clearInterval(ticker);
    };
  }, [loadData]);

  useEffect(() => {
    if (!user) return;
    const sub = subscribeToRiderEvents(user.id, (evt) => {
      if (evt.type === 'RIDER_OFFER_CREATED') {
        toast.info(evt.message || `New delivery offer for Order #${evt.orderId}`);
        loadData();
      } else if (evt.type === 'RIDER_OFFER_EXPIRED') {
        toast.warning(evt.message || `Offer #${evt.offerId} expired`);
        loadData();
      }
    });
    return () => sub.close();
  }, [user, loadData]);

  const sendCurrentPosition = useCallback(async () => {
    if (!user || !sharingRef.current) return;
    if (!navigator.geolocation) {
      setGeoError('Browser geolocation is not supported on this device.');
      sharingRef.current = false;
      setSharingLocation(false);
      return;
    }
    const requestEpoch = gpsEpochRef.current;
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        if (!sharingRef.current || requestEpoch !== gpsEpochRef.current) return;
        try {
          setGeoError(null);
          await riderService.updateLocation(
            user.id,
            pos.coords.latitude,
            pos.coords.longitude
          );
          if (sharingRef.current && requestEpoch === gpsEpochRef.current) {
            await loadData();
          }
        } catch (err) {
          if (sharingRef.current) {
            toast.error(extractErrorMessage(err, 'Failed to push GPS location'));
          }
        }
      },
      (err) => {
        if (!sharingRef.current || requestEpoch !== gpsEpochRef.current) return;
        setGeoError(
          `Location permission unavailable (${err.message}). No fake coordinates were sent.`
        );
        sharingRef.current = false;
        setSharingLocation(false);
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }, [user, loadData]);

  useEffect(() => {
    if (sharingLocation) {
      sharingRef.current = true;
      sendCurrentPosition();
      intervalRef.current = window.setInterval(sendCurrentPosition, 5000);
    } else if (intervalRef.current !== null) {
      window.clearInterval(intervalRef.current);
      intervalRef.current = null;
    }
    return () => {
      if (intervalRef.current !== null) {
        window.clearInterval(intervalRef.current);
        intervalRef.current = null;
      }
    };
  }, [sharingLocation, sendCurrentPosition]);

  const toggleOnline = async () => {
    if (!user) return;
    if (sharingLocation) {
      sharingRef.current = false;
      gpsEpochRef.current += 1;
      if (intervalRef.current !== null) {
        window.clearInterval(intervalRef.current);
        intervalRef.current = null;
      }
      setSharingLocation(false);
      try {
        const offlineStatus = await riderService.markOffline(user.id);
        setStatus(offlineStatus);
        toast.info(offlineStatus.online ? 'Still online on backend' : 'You are now OFFLINE');
      } catch (err) {
        toast.error(extractErrorMessage(err, 'Failed to update offline status'));
      }
    } else {
      gpsEpochRef.current += 1;
      sharingRef.current = true;
      setSharingLocation(true);
    }
  };

  const handleAcceptOffer = async (offerId: number) => {
    if (!user) return;
    try {
      const resp = await riderService.acceptOffer(user.id, offerId);
      toast.success(`Assigned to Order #${resp.orderId}!`);
      await loadData();
      setActiveTab('deliveries');
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not accept offer'));
      await loadData();
    }
  };

  const handleRejectOffer = async (offerId: number) => {
    if (!user) return;
    try {
      const resp = await riderService.rejectOffer(user.id, offerId);
      toast.info(resp.message || 'Offer rejected; rotating to next rider');
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not reject offer'));
      await loadData();
    }
  };

  const handleDeliveryStatus = async (orderId: number, next: 'PICKED_UP' | 'DELIVERED') => {
    try {
      await orderService.updateStatus(orderId, next);
      toast.success(`Order #${orderId} updated to ${next}`);
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update order status'));
    }
  };

  const activeDeliveries = orders.filter((o) => ['READY', 'PICKED_UP'].includes(o.status));
  const completedDeliveries = orders.filter((o) => o.status === 'DELIVERED');
  const deliveredOrderValue = completedDeliveries.reduce(
    (sum, o) => sum + Number(o.totalAmount || 0),
    0
  );
  const usedCap = status?.activeAssignmentsCount ?? 0;
  const maxCap = Math.max(1, status?.capacity ?? user?.riderCapacity ?? 1);
  const capPct = Math.min(100, Math.round((usedCap / maxCap) * 100));

  const getSecondsLeft = (expiresAt?: string): number | null => {
    if (!expiresAt) return null;
    const ms = new Date(expiresAt).getTime() - nowMs;
    return Math.max(0, Math.ceil(ms / 1000));
  };

  return (
    <DashboardLayout
      title={user?.name || 'Rider Dashboard'}
      subtitle="Mobile-ready rider app — toggle GPS availability, respond to 30s offers, and complete deliveries."
      navItems={NAV_ITEMS}
      activeTab={activeTab}
      onTabChange={setActiveTab}
    >
      {/* Prominent Mobile-Friendly Online/Offline Bar */}
      <div className="card p-4 mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <button
            onClick={toggleOnline}
            className={`px-5 py-2.5 rounded-xl text-sm font-bold inline-flex items-center gap-2 transition-colors shadow-sm cursor-pointer ${
              sharingLocation
                ? 'bg-[#16A34A] hover:bg-emerald-700 text-white'
                : 'bg-[#172033] hover:bg-slate-800 text-white'
            }`}
          >
            <Power className="w-4 h-4" />
            {sharingLocation ? 'Go Offline (GPS Active)' : 'Go Online (Share GPS)'}
          </button>
          <span
            className={`text-xs font-bold px-3 py-1 rounded-full border inline-flex items-center gap-1.5 ${
              status?.online
                ? 'bg-emerald-50 text-[#16A34A] border-emerald-200'
                : 'bg-slate-100 text-[#64748B] border-slate-200'
            }`}
          >
            <span
              className={`w-2 h-2 rounded-full ${
                status?.online ? 'bg-[#16A34A] animate-pulse' : 'bg-slate-400'
              }`}
            />
            Backend: {status?.online ? 'ONLINE' : 'OFFLINE'}
          </span>
        </div>

        <button
          onClick={loadData}
          disabled={loading}
          className="px-3.5 py-2 rounded-xl bg-white border border-slate-200 text-xs font-semibold text-[#172033] hover:bg-slate-50 inline-flex items-center gap-1.5 cursor-pointer"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {geoError && (
        <div className="mb-5 p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-sm text-amber-800">
          {geoError}
        </div>
      )}

      {activeTab === 'overview' && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard label="Pending Offers" value={offers.length} icon={Bell} tone="warning" />
            <StatCard
              label="Active Deliveries"
              value={activeDeliveries.length}
              icon={Truck}
              tone="primary"
            />
            <StatCard
              label="Completed Deliveries"
              value={completedDeliveries.length}
              icon={CheckCircle2}
              tone="success"
            />
            <StatCard
              label="Order Value Delivered"
              value={formatCurrency(deliveredOrderValue)}
              subtitle="Sum of delivered order totals"
              icon={IndianRupee}
            />
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
            <div className="card p-5 space-y-3">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Gauge className="w-5 h-5 text-[#E53935]" />
                  <h3 className="font-bold text-[#172033]">Delivery Capacity</h3>
                </div>
                <span className="text-sm font-extrabold text-[#172033]">
                  {usedCap} / {status?.capacity ?? user?.riderCapacity ?? 0}
                </span>
              </div>
              <div className="w-full h-3 rounded-full bg-slate-100 overflow-hidden">
                <div
                  className="h-full rounded-full bg-[#E53935] transition-all"
                  style={{ width: `${capPct}%` }}
                />
              </div>
              <p className="text-xs text-[#64748B]">
                Capacity is reserved atomically on offer acceptance and released upon delivery.
              </p>
            </div>

            <div className="card p-5 flex items-start gap-3">
              <div className="p-2.5 rounded-xl bg-red-50 text-[#E53935]">
                <MapPin className="w-5 h-5" />
              </div>
              <div>
                <h3 className="font-bold text-[#172033]">Latest Recorded GPS</h3>
                <p className="text-sm text-[#172033] font-semibold mt-1">
                  {status?.lat != null && status?.lng != null
                    ? `${status.lat.toFixed(5)}, ${status.lng.toFixed(5)}`
                    : 'No coordinates sent yet'}
                </p>
                <p className="text-xs text-[#64748B] mt-1">
                  {status?.lastUpdatedAt
                    ? `Last ping: ${formatTime(status.lastUpdatedAt)} • Offline after 60s inactivity`
                    : 'Tap "Go Online (Share GPS)" to stream live coordinates every 5 seconds.'}
                </p>
              </div>
            </div>
          </div>
        </div>
      )}

      {activeTab === 'offers' && (
        <div className="space-y-4">
          {offers.length === 0 ? (
            <EmptyState
              icon={Bell}
              title="No pending delivery offers"
              description="Stay online with GPS active to receive nearby READY orders automatically."
            />
          ) : (
            offers.map((offer) => {
              const secsLeft = getSecondsLeft(offer.expires_at);
              const pct = secsLeft !== null ? Math.min(100, (secsLeft / 30) * 100) : 100;
              return (
                <div
                  key={offer.offer_id}
                  className="card overflow-hidden border-l-4 border-l-[#E53935]"
                >
                  <div className="p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-xs font-extrabold uppercase text-[#E53935]">
                          Offer #{offer.offer_id}
                        </span>
                        {secsLeft !== null && (
                          <span
                            className={`inline-flex items-center gap-1 text-xs font-bold px-2.5 py-0.5 rounded-full ${
                              secsLeft <= 10
                                ? 'bg-red-100 text-[#B71C1C]'
                                : 'bg-amber-100 text-amber-800'
                            }`}
                          >
                            <Clock className="w-3 h-3" />
                            {secsLeft}s remaining
                          </span>
                        )}
                        {offer.distance_km != null && (
                          <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#64748B]">
                            <Navigation className="w-3 h-3 text-[#E53935]" />
                            {offer.distance_km.toFixed(2)} km away
                          </span>
                        )}
                      </div>
                      <h3 className="text-lg font-bold text-[#172033]">
                        Order #{offer.order_id}
                        {offer.restaurant_name ? ` — ${offer.restaurant_name}` : ''}
                      </h3>
                      <div className="text-xs text-[#64748B] space-y-0.5">
                        {offer.pickup_location && (
                          <p>
                            Pickup: {offer.pickup_location.lat.toFixed(4)},{' '}
                            {offer.pickup_location.lng.toFixed(4)}
                          </p>
                        )}
                        <p>
                          Drop:{' '}
                          {offer.delivery_address ||
                            (offer.delivery_location
                              ? `${offer.delivery_location.lat.toFixed(4)}, ${offer.delivery_location.lng.toFixed(4)}`
                              : 'See order details')}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-2.5 shrink-0">
                      <button
                        onClick={() => handleRejectOffer(offer.offer_id)}
                        className="flex-1 sm:flex-initial px-5 py-2.5 rounded-xl border border-slate-200 hover:bg-red-50 hover:text-[#B71C1C] hover:border-red-200 text-sm font-bold text-[#172033] transition-colors cursor-pointer"
                      >
                        Reject
                      </button>
                      <button
                        disabled={secsLeft === 0}
                        onClick={() => handleAcceptOffer(offer.offer_id)}
                        className="flex-1 sm:flex-initial px-6 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-bold transition-colors disabled:opacity-50 cursor-pointer"
                      >
                        Accept
                      </button>
                    </div>
                  </div>
                  <div className="h-1.5 bg-slate-100">
                    <div
                      className={`h-full transition-all duration-1000 ${
                        secsLeft !== null && secsLeft <= 10 ? 'bg-[#E53935]' : 'bg-[#F59E0B]'
                      }`}
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </div>
              );
            })
          )}
        </div>
      )}

      {activeTab === 'deliveries' && (
        <div className="space-y-3">
          {orders.length === 0 ? (
            <EmptyState
              icon={Truck}
              title="No deliveries yet"
              description="Accepted delivery offers will appear here with Pickup and Delivered controls."
            />
          ) : (
            orders.map((o) => (
              <div
                key={o.id}
                className="card p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
              >
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-extrabold text-[#172033]">Order #{o.id}</span>
                    <OrderStatusBadge status={o.status} />
                  </div>
                  <p className="text-sm font-medium text-[#172033]">
                    {formatDisplayRestaurantName(o.restaurantName)}
                  </p>
                  <p className="text-xs text-[#64748B]">
                    Drop: {o.deliveryAddress || 'Not specified'} • {formatCurrency(o.totalAmount)}
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {o.status === 'READY' && (
                    <button
                      onClick={() => handleDeliveryStatus(o.id, 'PICKED_UP')}
                      className="w-full sm:w-auto px-4 py-2.5 rounded-xl bg-purple-600 text-white text-xs font-bold hover:bg-purple-700 cursor-pointer"
                    >
                      Mark as Picked Up
                    </button>
                  )}
                  {o.status === 'PICKED_UP' && (
                    <button
                      onClick={() => handleDeliveryStatus(o.id, 'DELIVERED')}
                      className="w-full sm:w-auto px-4 py-2.5 rounded-xl bg-[#16A34A] text-white text-xs font-bold hover:bg-emerald-700 cursor-pointer"
                    >
                      Mark as Delivered
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}
      {activeTab === 'profile' && <ProfilePage />}
    </DashboardLayout>
  );
};
