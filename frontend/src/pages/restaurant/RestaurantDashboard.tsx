import React, { useCallback, useEffect, useState } from 'react';
import {
  BarChart3,
  CheckCircle2,
  ChefHat,
  Clock,
  IndianRupee,
  LayoutDashboard,
  MapPin,
  Plus,
  RefreshCw,
  ShoppingBag,
  User,
  UtensilsCrossed,
} from 'lucide-react';
import { ProfilePage } from '../profile/ProfilePage';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { toast } from 'sonner';
import { SmartImage } from '../../components/common/SmartImage';
import { StatCard } from '../../components/common/StatCard';
import { OrderStatusBadge, PaymentStatusBadge } from '../../components/common/StatusBadge';
import { ConfirmModal, EmptyState, VegBadge } from '../../components/common/UiFeedback';
import { DashboardLayout, type NavItem } from '../../components/layout/DashboardLayout';
import { useAuth } from '../../context/AuthContext';
import { orderService } from '../../services/orderService';
import type { MenuItemDto, OrderResponse, OrderStatus } from '../../types';
import {
  extractErrorMessage,
  formatCurrency,
  formatDisplayRiderName,
  formatTime,
} from '../../utils/format';
import { CATEGORY_IMAGES, getFoodImage, isNonVegItem } from '../../utils/media';

const DEFAULT_MENU_CATEGORIES = Object.keys(CATEGORY_IMAGES);

const NAV_ITEMS: NavItem[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'orders', label: 'Orders', icon: ShoppingBag },
  { id: 'menu', label: 'Menu Manager', icon: UtensilsCrossed },
  { id: 'analytics', label: 'Analytics', icon: BarChart3 },
  { id: 'profile', label: 'Profile', icon: User },
];

type OrderFilter = 'ALL' | 'WAITING' | 'PREPARING' | 'READY' | 'DONE';

export const RestaurantDashboard: React.FC = () => {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [orderFilter, setOrderFilter] = useState<OrderFilter>('ALL');
  const [orders, setOrders] = useState<OrderResponse[]>([]);
  const [menu, setMenu] = useState<MenuItemDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [rejectTarget, setRejectTarget] = useState<OrderResponse | null>(null);

  const [itemName, setItemName] = useState('');
  const [itemDesc, setItemDesc] = useState('');
  const [itemCategory, setItemCategory] = useState('Mains');
  const [customCategory, setCustomCategory] = useState('');
  const [menuCategoryFilter, setMenuCategoryFilter] = useState<string>('All');
  const [itemPrice, setItemPrice] = useState('');
  const [savingItem, setSavingItem] = useState(false);

  const [restLat, setRestLat] = useState('');
  const [restLng, setRestLng] = useState('');
  const [savingLocation, setSavingLocation] = useState(false);

  const loadData = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    try {
      const [ordersData, menuData] = await Promise.all([
        orderService.listOrders(),
        orderService.getRestaurantMenu(user.id),
      ]);
      setOrders(ordersData);
      setMenu(menuData);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to load restaurant dashboard'));
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleStatusUpdate = async (orderId: number, status: OrderStatus, reason?: string) => {
    try {
      await orderService.updateStatus(orderId, status, reason);
      toast.success(`Order #${orderId} marked ${status}`);
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, `Could not move order to ${status}`));
    }
  };

  const handleRetryDispatch = async (orderId: number) => {
    try {
      await orderService.retryDispatch(orderId);
      toast.success(`Retrying rider dispatch for Order #${orderId}`);
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not retry dispatch'));
    }
  };

  const handleSaveLocation = async (lat: number, lng: number) => {
    if (!user) return;
    setSavingLocation(true);
    try {
      await orderService.updateRestaurantLocation(user.id, lat, lng);
      setRestLat(String(lat));
      setRestLng(String(lng));
      toast.success('Restaurant pickup location saved! Retrying waiting READY orders.');
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to save restaurant location'));
    } finally {
      setSavingLocation(false);
    }
  };

  const handleUseBrowserGps = () => {
    if (!navigator.geolocation) {
      toast.error('Browser geolocation is not supported');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => handleSaveLocation(pos.coords.latitude, pos.coords.longitude),
      (err) => toast.error(`Could not read browser GPS: ${err.message}`),
      { enableHighAccuracy: true, timeout: 10000 }
    );
  };

  const handleAddMenuItem = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!itemName.trim() || !Number(itemPrice)) return;
    const resolvedCategory =
      itemCategory === '__custom__' ? customCategory.trim() || 'Mains' : itemCategory.trim() || 'Mains';
    setSavingItem(true);
    try {
      await orderService.addMenuItem({
        name: itemName.trim(),
        description: itemDesc.trim() || undefined,
        category: resolvedCategory,
        price: Number(itemPrice),
        available: true,
      });
      toast.success(`Published "${itemName.trim()}" under ${resolvedCategory}`);
      setItemName('');
      setItemDesc('');
      setCustomCategory('');
      setItemCategory(resolvedCategory);
      setItemPrice('');
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to add menu item'));
    } finally {
      setSavingItem(false);
    }
  };

  const incoming = orders.filter((o) => o.status === 'PLACED');
  const preparing = orders.filter((o) => o.status === 'ACCEPTED');
  const activeDispatch = orders.filter((o) => ['READY', 'PICKED_UP'].includes(o.status));
  const completed = orders.filter((o) => o.status === 'DELIVERED');
  const totalRevenue = orders
    .filter((o) => o.paymentStatus === 'SUCCEEDED' && o.status !== 'CANCELLED')
    .reduce((sum, o) => sum + Number(o.totalAmount || 0), 0);

  const filteredOrders = orders.filter((o) => {
    if (orderFilter === 'WAITING') return o.status === 'PLACED';
    if (orderFilter === 'PREPARING') return o.status === 'ACCEPTED';
    if (orderFilter === 'READY') return ['READY', 'PICKED_UP'].includes(o.status);
    if (orderFilter === 'DONE') return ['DELIVERED', 'CANCELLED'].includes(o.status);
    return true;
  });

  const statusChartData = (
    ['PLACED', 'ACCEPTED', 'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'] as OrderStatus[]
  ).map((status) => ({
    status: status.replace('_', ' '),
    count: orders.filter((o) => o.status === status).length,
  }));

  const renderOrderRow = (o: OrderResponse) => (
    <tr key={o.id} className="hover:bg-slate-50/70">
      <td className="px-5 py-3.5 font-bold text-[#172033]">#{o.id}</td>
      <td className="px-5 py-3.5 text-[#64748B] max-w-[240px]">
        <div className="truncate">{o.items.map((i) => `${i.quantity}x ${i.name}`).join(', ')}</div>
      </td>
      <td className="px-5 py-3.5 font-bold text-[#172033] whitespace-nowrap">
        {formatCurrency(o.totalAmount)}
      </td>
      <td className="px-5 py-3.5">
        <OrderStatusBadge status={o.status} />
      </td>
      <td className="px-5 py-3.5">
        <PaymentStatusBadge status={o.paymentStatus} />
      </td>
      <td className="px-5 py-3.5 text-xs text-[#64748B]">
        {o.riderId ? (
          <span className="font-semibold text-[#16A34A]">
            {formatDisplayRiderName(o.riderName)}
          </span>
        ) : o.status === 'READY' ? (
          <div className="space-y-1">
            <span className="font-semibold text-[#F59E0B] block">
              {o.dispatchReason === 'MISSING_RESTAURANT_COORDINATES'
                ? 'Set pickup location'
                : o.dispatchStatus === 'EXHAUSTED'
                ? 'No rider available'
                : o.dispatchStatus === 'WAITING_OFFER'
                ? 'Offer sent to rider'
                : 'Searching rider...'}
            </span>
            {o.dispatchStatus === 'EXHAUSTED' && (
              <button
                onClick={() => handleRetryDispatch(o.id)}
                className="text-[11px] font-bold text-[#E53935] hover:underline cursor-pointer"
              >
                Retry Dispatch
              </button>
            )}
          </div>
        ) : (
          '—'
        )}
      </td>
      <td className="px-5 py-3.5 text-[#64748B] whitespace-nowrap text-xs">
        {formatTime(o.createdAt)}
      </td>
      <td className="px-5 py-3.5 text-right whitespace-nowrap space-x-2">
        {o.status === 'PLACED' && o.paymentStatus === 'SUCCEEDED' && (
          <button
            onClick={() => handleStatusUpdate(o.id, 'ACCEPTED')}
            className="px-3 py-1.5 rounded-lg bg-blue-600 text-white text-xs font-semibold hover:bg-blue-700 cursor-pointer"
          >
            Accept
          </button>
        )}
        {o.status === 'ACCEPTED' && (
          <button
            onClick={() => handleStatusUpdate(o.id, 'READY')}
            className="px-3 py-1.5 rounded-lg bg-[#E53935] text-white text-xs font-semibold hover:bg-[#B71C1C] cursor-pointer"
          >
            Mark as READY
          </button>
        )}
        {['PLACED', 'ACCEPTED', 'READY'].includes(o.status) && (
          <button
            onClick={() => setRejectTarget(o)}
            className="px-2.5 py-1.5 rounded-lg border border-slate-200 text-xs font-semibold text-[#64748B] hover:text-[#B71C1C] hover:border-red-200 cursor-pointer"
          >
            {o.status === 'PLACED' ? 'Reject' : 'Cancel'}
          </button>
        )}
      </td>
    </tr>
  );

  return (
    <DashboardLayout
      title={user?.name || 'Restaurant Dashboard'}
      subtitle="Accept paid orders, trigger automatic nearest-rider dispatch on READY, and manage your menu."
      navItems={NAV_ITEMS}
      activeTab={activeTab}
      onTabChange={setActiveTab}
    >
      <div className="flex justify-end mb-4">
        <button
          onClick={loadData}
          disabled={loading}
          className="px-3.5 py-2 rounded-xl bg-white border border-slate-200 text-xs font-semibold text-[#172033] hover:bg-slate-50 inline-flex items-center gap-1.5 cursor-pointer"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {activeTab === 'overview' && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
            <StatCard label="Total Orders" value={orders.length} icon={ShoppingBag} />
            <StatCard label="Pending" value={incoming.length} icon={Clock} tone="warning" />
            <StatCard label="Preparing" value={preparing.length} icon={ChefHat} tone="primary" />
            <StatCard label="Completed" value={completed.length} icon={CheckCircle2} tone="success" />
            <StatCard
              label="Paid Revenue"
              value={formatCurrency(totalRevenue)}
              subtitle={`${activeDispatch.length} active dispatch`}
              icon={IndianRupee}
              tone="success"
            />
          </div>

          {/* Restaurant Pickup Location Card */}
          <div className="card p-5 flex flex-wrap items-end justify-between gap-4">
            <div className="flex items-start gap-3">
              <div className="p-2.5 rounded-xl bg-red-50 text-[#E53935]">
                <MapPin className="w-5 h-5" />
              </div>
              <div>
                <h3 className="font-bold text-sm text-[#172033]">Restaurant Pickup Location</h3>
                <p className="text-xs text-[#64748B] mt-0.5">
                  Required for nearest-rider dispatch. Saving updates your coordinates and retries
                  waiting READY orders.
                </p>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <input
                value={restLat}
                onChange={(e) => setRestLat(e.target.value)}
                placeholder="Lat (e.g. 18.5362)"
                className="w-36 px-3 py-2 rounded-xl border border-slate-200 text-xs"
              />
              <input
                value={restLng}
                onChange={(e) => setRestLng(e.target.value)}
                placeholder="Lng (e.g. 73.8939)"
                className="w-36 px-3 py-2 rounded-xl border border-slate-200 text-xs"
              />
              <button
                disabled={savingLocation || !restLat || !restLng}
                onClick={() => handleSaveLocation(Number(restLat), Number(restLng))}
                className="px-3.5 py-2 rounded-xl bg-[#172033] text-white text-xs font-semibold hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
              >
                Save Coords
              </button>
              <button
                disabled={savingLocation}
                onClick={handleUseBrowserGps}
                className="px-3.5 py-2 rounded-xl bg-[#E53935] text-white text-xs font-semibold hover:bg-[#B71C1C] disabled:opacity-50 cursor-pointer"
              >
                Use My GPS
              </button>
            </div>
          </div>

          <div className="card overflow-hidden">
            <div className="px-5 py-4 border-b border-slate-200">
              <h3 className="font-bold text-[#172033]">Active Order Queue</h3>
              <p className="text-xs text-[#64748B]">
                Accept paid orders, then mark them READY to dispatch the nearest online rider.
              </p>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 border-b border-slate-200 text-left text-xs font-semibold text-[#64748B] uppercase">
                  <tr>
                    <th className="px-5 py-3">Order</th>
                    <th className="px-5 py-3">Items</th>
                    <th className="px-5 py-3">Total</th>
                    <th className="px-5 py-3">Status</th>
                    <th className="px-5 py-3">Payment</th>
                    <th className="px-5 py-3">Rider Dispatch</th>
                    <th className="px-5 py-3">Created</th>
                    <th className="px-5 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {orders.filter((o) => !['DELIVERED', 'CANCELLED'].includes(o.status)).length ===
                  0 ? (
                    <tr>
                      <td colSpan={8} className="px-5 py-10 text-center text-[#64748B]">
                        No active orders right now.
                      </td>
                    </tr>
                  ) : (
                    orders
                      .filter((o) => !['DELIVERED', 'CANCELLED'].includes(o.status))
                      .map(renderOrderRow)
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {activeTab === 'orders' && (
        <div className="space-y-4">
          <div className="flex flex-wrap gap-2">
            {(
              [
                ['ALL', 'All Orders'],
                ['WAITING', 'Pending (PLACED)'],
                ['PREPARING', 'Preparing'],
                ['READY', 'READY / Dispatched'],
                ['DONE', 'Completed / Cancelled'],
              ] as [OrderFilter, string][]
            ).map(([key, label]) => (
              <button
                key={key}
                onClick={() => setOrderFilter(key)}
                className={`px-3.5 py-1.5 rounded-full text-xs font-semibold border transition-colors cursor-pointer ${
                  orderFilter === key
                    ? 'bg-[#E53935] text-white border-[#E53935]'
                    : 'bg-white text-[#172033] border-slate-200 hover:border-red-200'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 border-b border-slate-200 text-left text-xs font-semibold text-[#64748B] uppercase">
                  <tr>
                    <th className="px-5 py-3">Order</th>
                    <th className="px-5 py-3">Items</th>
                    <th className="px-5 py-3">Total</th>
                    <th className="px-5 py-3">Status</th>
                    <th className="px-5 py-3">Payment</th>
                    <th className="px-5 py-3">Rider Dispatch</th>
                    <th className="px-5 py-3">Created</th>
                    <th className="px-5 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filteredOrders.length === 0 ? (
                    <tr>
                      <td colSpan={8} className="px-5 py-10 text-center text-[#64748B]">
                        No orders match this filter.
                      </td>
                    </tr>
                  ) : (
                    filteredOrders.map(renderOrderRow)
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {activeTab === 'menu' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          <form onSubmit={handleAddMenuItem} className="lg:col-span-4 card p-5 space-y-4 h-fit sticky top-6">
            <h3 className="font-bold text-[#172033] flex items-center gap-2">
              <Plus className="w-4 h-4 text-[#E53935]" />
              Add Menu Item
            </h3>
            <input
              required
              value={itemName}
              onChange={(e) => setItemName(e.target.value)}
              placeholder="Dish name"
              className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
            />
            <textarea
              rows={2}
              value={itemDesc}
              onChange={(e) => setItemDesc(e.target.value)}
              placeholder="Short appetizing description"
              className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
            />
            <div className="grid grid-cols-2 gap-2.5">
              <div>
                <label className="block text-[11px] font-semibold text-[#64748B] mb-1">
                  Category
                </label>
                <select
                  value={itemCategory}
                  onChange={(e) => setItemCategory(e.target.value)}
                  className="w-full px-3 py-2.5 rounded-xl border border-slate-200 bg-white text-sm text-[#172033] focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
                >
                  {[
                    ...new Set([
                      ...DEFAULT_MENU_CATEGORIES,
                      ...menu.map((m) => (m.category || 'Mains').trim()),
                    ]),
                  ].map((cat) => (
                    <option key={cat} value={cat}>
                      {cat}
                    </option>
                  ))}
                  <option value="__custom__">+ Custom Category</option>
                </select>
              </div>
              <div>
                <label className="block text-[11px] font-semibold text-[#64748B] mb-1">
                  Price (₹)
                </label>
                <input
                  required
                  type="number"
                  min={1}
                  step="0.01"
                  value={itemPrice}
                  onChange={(e) => setItemPrice(e.target.value)}
                  placeholder="e.g. 249"
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
                />
              </div>
            </div>
            {itemCategory === '__custom__' && (
              <input
                required
                value={customCategory}
                onChange={(e) => setCustomCategory(e.target.value)}
                placeholder="Enter new category name"
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
              />
            )}
            <button
              type="submit"
              disabled={savingItem}
              className="w-full py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white font-semibold text-sm cursor-pointer disabled:opacity-60"
            >
              {savingItem ? 'Publishing...' : 'Publish Dish'}
            </button>
          </form>

          <div className="lg:col-span-8 space-y-5">
            {(() => {
              const grouped = menu.reduce<Record<string, MenuItemDto[]>>((acc, item) => {
                const cat = (item.category || 'Mains').trim();
                if (!acc[cat]) acc[cat] = [];
                acc[cat].push(item);
                return acc;
              }, {});
              const categories = Object.keys(grouped).sort((a, b) => a.localeCompare(b));
              const visibleCategories =
                menuCategoryFilter === 'All'
                  ? categories
                  : categories.filter((c) => c === menuCategoryFilter);

              return (
                <>
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <h3 className="font-bold text-[#172033]">
                      Published Menu ({menu.length} items • {categories.length} categories)
                    </h3>
                  </div>

                  {categories.length > 0 && (
                    <div className="flex flex-wrap gap-2">
                      {['All', ...categories].map((cat) => (
                        <button
                          key={cat}
                          type="button"
                          onClick={() => setMenuCategoryFilter(cat)}
                          className={`px-3 py-1.5 rounded-full text-xs font-semibold border transition-colors cursor-pointer ${
                            menuCategoryFilter === cat
                              ? 'bg-[#E53935] text-white border-[#E53935]'
                              : 'bg-white text-[#172033] border-slate-200 hover:border-red-200'
                          }`}
                        >
                          {cat} ({cat === 'All' ? menu.length : grouped[cat].length})
                        </button>
                      ))}
                    </div>
                  )}

                  {menu.length === 0 ? (
                    <EmptyState
                      icon={UtensilsCrossed}
                      title="Your menu is empty"
                      description="Select a category on the left to publish your first dish for customers."
                    />
                  ) : (
                    <div className="space-y-6">
                      {visibleCategories.map((cat) => (
                        <div key={cat} className="space-y-3">
                          <div className="flex items-center justify-between border-b border-slate-200 pb-1.5">
                            <h4 className="text-sm font-extrabold text-[#172033] uppercase tracking-wide">
                              {cat}
                            </h4>
                            <span className="text-xs font-semibold text-[#64748B]">
                              {grouped[cat].length} {grouped[cat].length === 1 ? 'item' : 'items'}
                            </span>
                          </div>
                          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                            {grouped[cat].map((item) => (
                              <div
                                key={item.id ?? item.name}
                                className="card overflow-hidden flex gap-3 p-3"
                              >
                                <div className="w-24 h-24 rounded-xl overflow-hidden bg-slate-100 shrink-0">
                                  <SmartImage
                                    src={getFoodImage(item.name, item.category)}
                                    alt={item.name}
                                    className="w-full h-full"
                                  />
                                </div>
                                <div className="flex-1 min-w-0 flex flex-col justify-between">
                                  <div>
                                    <div className="flex items-center gap-1.5">
                                      <VegBadge isNonVeg={isNonVegItem(item.name)} />
                                      <span className="text-[11px] font-semibold text-[#64748B]">
                                        {item.category || 'Mains'}
                                      </span>
                                    </div>
                                    <p className="font-bold text-[#172033] text-sm mt-1 truncate">
                                      {item.name}
                                    </p>
                                    {item.description && (
                                      <p className="text-xs text-[#64748B] line-clamp-2 mt-0.5">
                                        {item.description}
                                      </p>
                                    )}
                                  </div>
                                  <p className="font-extrabold text-[#E53935] text-sm mt-1">
                                    {formatCurrency(item.price)}
                                  </p>
                                </div>
                              </div>
                            ))}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </>
              );
            })()}
          </div>
        </div>
      )}

      {activeTab === 'analytics' && (
        <div className="card p-6">
          <h3 className="font-bold text-[#172033] mb-1">Order Status Distribution</h3>
          <p className="text-xs text-[#64748B] mb-6">
            Computed directly from your restaurant&apos;s records in MongoDB Atlas.
          </p>
          <div className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={statusChartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                <XAxis dataKey="status" tick={{ fontSize: 12, fill: '#64748B' }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 12, fill: '#64748B' }} />
                <Tooltip />
                <Bar dataKey="count" fill="#E53935" radius={[8, 8, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {activeTab === 'profile' && <ProfilePage />}

      <ConfirmModal
        open={rejectTarget !== null}
        title={rejectTarget?.status === 'PLACED' ? 'Reject this order?' : 'Cancel this order?'}
        message={`Order #${rejectTarget?.id ?? ''} will be cancelled and dispatch will stop immediately.`}
        confirmLabel={rejectTarget?.status === 'PLACED' ? 'Reject Order' : 'Cancel Order'}
        onConfirm={() => {
          if (rejectTarget) {
            handleStatusUpdate(rejectTarget.id, 'CANCELLED', 'Rejected by restaurant');
          }
          setRejectTarget(null);
        }}
        onCancel={() => setRejectTarget(null)}
      />
    </DashboardLayout>
  );
};
