import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  Bot,
  Clock,
  CreditCard,
  LayoutDashboard,
  MapPin,
  Minus,
  PackageCheck,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  ShoppingBag,
  ShoppingCart,
  Store,
  Trash2,
  User,
} from 'lucide-react';
import { ProfilePage } from '../profile/ProfilePage';
import { toast } from 'sonner';
import { SmartImage } from '../../components/common/SmartImage';
import { StatCard } from '../../components/common/StatCard';
import { OrderStatusBadge, PaymentStatusBadge } from '../../components/common/StatusBadge';
import { CardSkeleton, ConfirmModal, EmptyState, VegBadge } from '../../components/common/UiFeedback';
import { DashboardLayout, type NavItem } from '../../components/layout/DashboardLayout';
import { AiSupportChat } from '../../components/tracking/AiSupportChat';
import { LiveTrackingPanel } from '../../components/tracking/LiveTrackingPanel';
import { useAuth } from '../../context/AuthContext';
import { orderService } from '../../services/orderService';
import type { OrderItem, OrderResponse, RestaurantDto } from '../../types';
import {
  extractErrorMessage,
  formatCurrency,
  formatDisplayRestaurantName,
  formatDisplayRiderName,
  formatTime,
  generateIdempotencyKey,
} from '../../utils/format';
import {
  POPULAR_CATEGORIES,
  getFoodImage,
  getRestaurantImage,
  isNonVegItem,
} from '../../utils/media';

const NAV_ITEMS: NavItem[] = [
  { id: 'restaurants', label: 'Order Food', icon: Store },
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'orders', label: 'My Orders', icon: ShoppingBag },
  { id: 'tracking', label: 'Live Tracking', icon: MapPin },
  { id: 'support', label: 'AI Support', icon: Bot },
  { id: 'profile', label: 'Profile', icon: User },
];

export const CustomerDashboard: React.FC = () => {
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const [activeTab, setActiveTab] = useState('restaurants');
  const [orders, setOrders] = useState<OrderResponse[]>([]);
  const [restaurants, setRestaurants] = useState<RestaurantDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [selectedOrderId, setSelectedOrderId] = useState<number | null>(null);

  // Discovery filters
  const [searchQuery, setSearchQuery] = useState(searchParams.get('q') || '');
  const [selectedCategory, setSelectedCategory] = useState<string>(searchParams.get('cat') || 'All');
  const [openRestaurantId, setOpenRestaurantId] = useState<number | null>(null);
  const [cancelTargetId, setCancelTargetId] = useState<number | null>(null);

  // Cart state
  const [cartRestaurantId, setCartRestaurantId] = useState<number | null>(null);
  const [cartItems, setCartItems] = useState<OrderItem[]>([]);
  const [deliveryAddress, setDeliveryAddress] = useState('');
  const [placingOrder, setPlacingOrder] = useState(false);
  const [payingOrderId, setPayingOrderId] = useState<number | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [ordersData, restaurantsData] = await Promise.all([
        orderService.listOrders(),
        orderService.listPublicRestaurants(),
      ]);
      setOrders(ordersData);
      setRestaurants(restaurantsData);
      if (ordersData.length > 0 && selectedOrderId === null) {
        setSelectedOrderId(ordersData[0].id);
      }
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to load dashboard data'));
    } finally {
      setLoading(false);
    }
  }, [selectedOrderId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Show only restaurants with menus first, but allow browsing all real restaurants.
  const sortedRestaurants = useMemo(() => {
    return [...restaurants].sort((a, b) => (b.menu?.length || 0) - (a.menu?.length || 0));
  }, [restaurants]);

  const filteredRestaurants = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return sortedRestaurants.filter((r) => {
      const matchesCat =
        selectedCategory === 'All' ||
        (r.menu || []).some(
          (m) => (m.category || '').toLowerCase() === selectedCategory.toLowerCase()
        );
      if (!matchesCat) return false;
      if (!q) return true;
      return (
        r.name.toLowerCase().includes(q) ||
        (r.menu || []).some(
          (m) =>
            m.name.toLowerCase().includes(q) ||
            (m.category || '').toLowerCase().includes(q) ||
            (m.description || '').toLowerCase().includes(q)
        )
      );
    });
  }, [sortedRestaurants, searchQuery, selectedCategory]);

  const openRestaurant = useMemo(
    () => restaurants.find((r) => r.id === openRestaurantId) ?? null,
    [restaurants, openRestaurantId]
  );

  const addToCart = (restaurantId: number, name: string, unitPrice: number) => {
    if (cartRestaurantId !== null && cartRestaurantId !== restaurantId && cartItems.length > 0) {
      toast.error('Clear your cart before ordering from a different restaurant');
      return;
    }
    setCartRestaurantId(restaurantId);
    setCartItems((prev) => {
      const idx = prev.findIndex((i) => i.name === name && i.unitPrice === unitPrice);
      if (idx >= 0) {
        const copy = [...prev];
        copy[idx] = { ...copy[idx], quantity: copy[idx].quantity + 1 };
        return copy;
      }
      return [...prev, { name, quantity: 1, unitPrice }];
    });
    toast.success(`Added ${name} to cart`);
  };

  const getCartQty = (restaurantId: number, name: string): number => {
    if (cartRestaurantId !== restaurantId) return 0;
    return cartItems.find((i) => i.name === name)?.quantity ?? 0;
  };

  const updateCartQtyByName = (restaurantId: number, name: string, delta: number) => {
    if (cartRestaurantId !== restaurantId) return;
    setCartItems((prev) => {
      const idx = prev.findIndex((i) => i.name === name);
      if (idx < 0) return prev;
      const copy = [...prev];
      const next = copy[idx].quantity + delta;
      if (next <= 0) copy.splice(idx, 1);
      else copy[idx] = { ...copy[idx], quantity: next };
      if (copy.length === 0) setCartRestaurantId(null);
      return copy;
    });
  };

  const updateCartQty = (idx: number, delta: number) => {
    setCartItems((prev) => {
      const copy = [...prev];
      const nextQty = copy[idx].quantity + delta;
      if (nextQty <= 0) copy.splice(idx, 1);
      else copy[idx] = { ...copy[idx], quantity: nextQty };
      if (copy.length === 0) setCartRestaurantId(null);
      return copy;
    });
  };

  const cartTotal = cartItems.reduce((sum, item) => sum + item.unitPrice * item.quantity, 0);
  const cartCount = cartItems.reduce((sum, item) => sum + item.quantity, 0);
  const cartRestaurantName = restaurants.find((r) => r.id === cartRestaurantId)?.name;

  const handlePlaceOrder = async () => {
    if (!cartRestaurantId || cartItems.length === 0) return;
    setPlacingOrder(true);
    try {
      const idemKey = generateIdempotencyKey();
      const restaurant = restaurants.find((r) => r.id === cartRestaurantId);
      const created = await orderService.createOrder(
        {
          restaurantId: cartRestaurantId,
          items: cartItems,
          restaurantLocation: restaurant?.location ?? undefined,
          deliveryAddress: deliveryAddress.trim() || undefined,
        },
        idemKey
      );
      toast.success(`Order #${created.id} placed! Click "Pay" to confirm payment.`);
      setCartItems([]);
      setCartRestaurantId(null);
      setDeliveryAddress('');
      setSelectedOrderId(created.id);
      await loadData();
      setActiveTab('orders');
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to place order'));
    } finally {
      setPlacingOrder(false);
    }
  };

  const handleConfirmCancel = async () => {
    if (cancelTargetId === null) return;
    const id = cancelTargetId;
    setCancelTargetId(null);
    try {
      await orderService.updateStatus(id, 'CANCELLED', 'Cancelled by customer');
      toast.success(`Order #${id} cancelled`);
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not cancel order'));
    }
  };

  const handlePayOrder = async (orderId: number) => {
    setPayingOrderId(orderId);
    try {
      const res = await orderService.payOrder(orderId);
      toast.success(res.message || 'Payment confirmed! Waiting for restaurant acceptance.');
      setSelectedOrderId(orderId);
      await loadData();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Payment failed'));
    } finally {
      setPayingOrderId(null);
    }
  };

  const activeOrders = orders.filter((o) => !['DELIVERED', 'CANCELLED'].includes(o.status));
  const completedOrders = orders.filter((o) => o.status === 'DELIVERED');
  const selectedOrder =
    orders.find((o) => o.id === selectedOrderId) ?? activeOrders[0] ?? orders[0] ?? null;

  return (
    <DashboardLayout
      title={`Welcome, ${user?.name || 'Customer'}`}
      subtitle="Explore kitchens, order freshly prepared food, track riders live, and get instant order help."
      navItems={NAV_ITEMS}
      activeTab={activeTab}
      onTabChange={(id) => {
        setActiveTab(id);
        if (id !== 'restaurants') setOpenRestaurantId(null);
      }}
    >
      <div className="flex items-center justify-between gap-3 mb-5">
        <div className="text-xs text-[#64748B] font-medium">
          {cartCount > 0 ? (
            <button
              onClick={() => setActiveTab('restaurants')}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-red-50 border border-red-200 text-[#B71C1C] font-semibold cursor-pointer"
            >
              <ShoppingCart className="w-3.5 h-3.5" />
              {cartCount} item(s) • {formatCurrency(cartTotal)}
            </button>
          ) : (
            <span>Fresh menus synced live</span>
          )}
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

      {/* ORDER FOOD TAB */}
      {activeTab === 'restaurants' && (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
          <div className="xl:col-span-8 space-y-5">
            {/* Search & Category Filter */}
            {!openRestaurant && (
              <>
                <div className="card p-3 flex items-center gap-3">
                  <Search className="w-4 h-4 text-[#64748B] ml-2 shrink-0" />
                  <input
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder="Search restaurants, biryani, pizza, dosa..."
                    className="flex-1 bg-transparent text-sm text-[#172033] focus:outline-none py-1"
                  />
                  {searchQuery && (
                    <button
                      onClick={() => setSearchQuery('')}
                      className="text-xs font-semibold text-[#64748B] hover:text-[#172033] px-2 cursor-pointer"
                    >
                      Clear
                    </button>
                  )}
                </div>

                <div className="flex gap-2 overflow-x-auto pb-1">
                  {['All', ...POPULAR_CATEGORIES].map((cat) => (
                    <button
                      key={cat}
                      onClick={() => setSelectedCategory(cat)}
                      className={`px-3.5 py-1.5 rounded-full text-xs font-semibold border whitespace-nowrap transition-colors cursor-pointer ${
                        selectedCategory === cat
                          ? 'bg-[#E53935] text-white border-[#E53935]'
                          : 'bg-white text-[#172033] border-slate-200 hover:border-red-200'
                      }`}
                    >
                      {cat}
                    </button>
                  ))}
                </div>

                {loading && restaurants.length === 0 ? (
                  <CardSkeleton count={4} />
                ) : filteredRestaurants.length === 0 ? (
                  <EmptyState
                    icon={Store}
                    title="No matching restaurants found"
                    description="Try clearing your search filter or choosing another food category."
                    actionLabel="Show All"
                    onAction={() => {
                      setSearchQuery('');
                      setSelectedCategory('All');
                    }}
                  />
                ) : (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
                    {filteredRestaurants.map((rest) => (
                      <div
                        key={rest.id}
                        onClick={() => setOpenRestaurantId(rest.id)}
                        className="card card-hover overflow-hidden flex flex-col cursor-pointer"
                      >
                        <div className="relative h-40 bg-slate-100">
                          <SmartImage
                            src={getRestaurantImage(rest.name, rest.id)}
                            alt={rest.name}
                            className="w-full h-full"
                          />
                          <span className="absolute top-3 right-3 px-2.5 py-1 rounded-full bg-white/95 text-[#172033] text-[11px] font-bold shadow-sm">
                            {rest.menu?.length || 0} dishes
                          </span>
                        </div>
                        <div className="p-4 flex-1 flex flex-col justify-between">
                          <div>
                            <h3 className="font-bold text-base text-[#172033]">{rest.name}</h3>
                            <p className="text-xs text-[#64748B] mt-0.5 truncate">
                              {rest.menu && rest.menu.length > 0
                                ? [...new Set(rest.menu.map((m) => m.category || 'Mains'))].join(' • ')
                                : 'No menu published yet'}
                            </p>
                          </div>
                          <div className="mt-3 pt-3 border-t border-slate-100 flex items-center justify-between text-xs">
                            <span className="text-[#64748B] inline-flex items-center gap-1">
                              <MapPin className="w-3.5 h-3.5 text-[#E53935]" />
                              {rest.location
                                ? `${rest.location.lat.toFixed(3)}, ${rest.location.lng.toFixed(3)}`
                                : 'Pune'}
                            </span>
                            <span className="font-bold text-[#E53935]">View Menu →</span>
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </>
            )}

            {/* RESTAURANT DETAILS & MENU VIEW */}
            {openRestaurant && (
              <div className="space-y-5">
                <button
                  onClick={() => setOpenRestaurantId(null)}
                  className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#64748B] hover:text-[#172033] cursor-pointer"
                >
                  <ArrowLeft className="w-4 h-4" />
                  All Restaurants
                </button>

                <div className="card overflow-hidden">
                  <div className="relative h-48 bg-slate-100">
                    <SmartImage
                      src={getRestaurantImage(openRestaurant.name, openRestaurant.id)}
                      alt={openRestaurant.name}
                      className="w-full h-full"
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-slate-900/75 via-slate-900/20 to-transparent" />
                    <div className="absolute bottom-4 left-5 right-5 text-white">
                      <h2 className="text-2xl font-extrabold">{openRestaurant.name}</h2>
                      <p className="text-xs text-slate-200 mt-1">
                        {openRestaurant.menu.length} items available
                        {openRestaurant.location
                          ? ` • Pickup (${openRestaurant.location.lat.toFixed(3)}, ${openRestaurant.location.lng.toFixed(3)})`
                          : ''}
                      </p>
                    </div>
                  </div>
                </div>

                {openRestaurant.menu.length === 0 ? (
                  <EmptyState
                    icon={Store}
                    title="Menu coming soon"
                    description="This restaurant has not published any menu items yet."
                    actionLabel="Browse Other Kitchens"
                    onAction={() => setOpenRestaurantId(null)}
                  />
                ) : (
                  <div className="space-y-3">
                    {openRestaurant.menu.map((item) => {
                      const qty = getCartQty(openRestaurant.id, item.name);
                      const nonVeg = isNonVegItem(item.name);
                      return (
                        <div
                          key={item.id ?? item.name}
                          className="card p-4 flex items-center justify-between gap-4 hover:border-red-200 transition-colors"
                        >
                          <div className="flex-1 min-w-0">
                            <div className="flex items-center gap-2">
                              <VegBadge isNonVeg={nonVeg} />
                              <span className="text-[11px] font-semibold text-[#64748B] uppercase tracking-wide">
                                {item.category || 'Mains'}
                              </span>
                            </div>
                            <h3 className="font-bold text-[#172033] text-base mt-1">{item.name}</h3>
                            {item.description && (
                              <p className="text-xs text-[#64748B] mt-1 line-clamp-2">
                                {item.description}
                              </p>
                            )}
                            <p className="text-sm font-extrabold text-[#172033] mt-2">
                              {formatCurrency(item.price)}
                            </p>
                          </div>

                          <div className="flex flex-col items-center gap-2 shrink-0">
                            <div className="w-24 h-20 rounded-xl overflow-hidden bg-slate-100 border border-slate-200">
                              <SmartImage
                                src={getFoodImage(item.name, item.category)}
                                alt={item.name}
                                className="w-full h-full"
                              />
                            </div>
                            {qty === 0 ? (
                              <button
                                onClick={() =>
                                  addToCart(openRestaurant.id, item.name, Number(item.price))
                                }
                                className="w-24 py-1.5 rounded-lg bg-white border border-[#E53935] text-[#E53935] hover:bg-[#E53935] hover:text-white text-xs font-extrabold transition-colors cursor-pointer"
                              >
                                ADD +
                              </button>
                            ) : (
                              <div className="w-24 flex items-center justify-between rounded-lg bg-[#E53935] text-white px-2 py-1">
                                <button
                                  onClick={() => updateCartQtyByName(openRestaurant.id, item.name, -1)}
                                  className="p-0.5 hover:bg-white/20 rounded cursor-pointer"
                                >
                                  <Minus className="w-3.5 h-3.5" />
                                </button>
                                <span className="text-xs font-bold">{qty}</span>
                                <button
                                  onClick={() => updateCartQtyByName(openRestaurant.id, item.name, 1)}
                                  className="p-0.5 hover:bg-white/20 rounded cursor-pointer"
                                >
                                  <Plus className="w-3.5 h-3.5" />
                                </button>
                              </div>
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            )}
          </div>

          {/* STICKY CART PANEL */}
          <div className="xl:col-span-4">
            <div className="card p-5 sticky top-6 space-y-4">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <div className="p-2 rounded-xl bg-red-50 text-[#E53935]">
                    <ShoppingCart className="w-4 h-4" />
                  </div>
                  <div>
                    <h3 className="font-bold text-[#172033]">Your Cart</h3>
                    {cartRestaurantName && (
                      <p className="text-[11px] text-[#64748B] truncate max-w-[180px]">
                        {cartRestaurantName}
                      </p>
                    )}
                  </div>
                </div>
                {cartItems.length > 0 && (
                  <button
                    onClick={() => {
                      setCartItems([]);
                      setCartRestaurantId(null);
                    }}
                    className="text-xs text-[#64748B] hover:text-[#B71C1C] inline-flex items-center gap-1 cursor-pointer"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                    Clear
                  </button>
                )}
              </div>

              {cartItems.length === 0 ? (
                <div className="py-8 text-center">
                  <ShoppingBag className="w-8 h-8 text-slate-300 mx-auto mb-2" />
                  <p className="text-sm font-medium text-[#172033]">Your cart is empty</p>
                  <p className="text-xs text-[#64748B] mt-0.5">
                    Select a restaurant and add dishes to begin checkout.
                  </p>
                </div>
              ) : (
                <>
                  <div className="space-y-2.5 max-h-60 overflow-y-auto pr-1">
                    {cartItems.map((item, idx) => (
                      <div
                        key={`${item.name}-${idx}`}
                        className="flex items-center justify-between gap-2 pb-2.5 border-b border-slate-100"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <VegBadge isNonVeg={isNonVegItem(item.name)} />
                            <p className="text-sm font-medium text-[#172033] truncate">
                              {item.name}
                            </p>
                          </div>
                          <p className="text-xs text-[#64748B] mt-0.5">
                            {formatCurrency(item.unitPrice)} × {item.quantity}
                          </p>
                        </div>
                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            onClick={() => updateCartQty(idx, -1)}
                            className="p-1 rounded-lg bg-slate-100 hover:bg-slate-200 cursor-pointer"
                          >
                            <Minus className="w-3.5 h-3.5" />
                          </button>
                          <span className="text-xs font-bold w-5 text-center">
                            {item.quantity}
                          </span>
                          <button
                            onClick={() => updateCartQty(idx, 1)}
                            className="p-1 rounded-lg bg-slate-100 hover:bg-slate-200 cursor-pointer"
                          >
                            <Plus className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>

                  <div>
                    <label className="block text-xs font-semibold text-[#172033] mb-1">
                      Delivery Address
                    </label>
                    <input
                      value={deliveryAddress}
                      onChange={(e) => setDeliveryAddress(e.target.value)}
                      placeholder="Flat / Street / Area, Pune"
                      className="w-full px-3 py-2 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
                    />
                  </div>

                  <div className="p-3.5 rounded-xl bg-[#F8FAFC] border border-slate-100 space-y-1.5 text-sm">
                    <div className="flex justify-between text-[#64748B]">
                      <span>Item Subtotal</span>
                      <span>{formatCurrency(cartTotal)}</span>
                    </div>
                    <div className="flex justify-between text-[#64748B]">
                      <span>Delivery Fee</span>
                      <span className="text-[#16A34A] font-semibold">Free</span>
                    </div>
                    <div className="flex justify-between font-extrabold text-[#172033] pt-2 border-t border-slate-200 text-base">
                      <span>To Pay</span>
                      <span className="text-[#E53935]">{formatCurrency(cartTotal)}</span>
                    </div>
                  </div>

                  <button
                    disabled={placingOrder}
                    onClick={handlePlaceOrder}
                    className="w-full py-3 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white font-bold text-sm shadow-sm transition-colors disabled:opacity-60 cursor-pointer"
                  >
                    {placingOrder ? 'Placing Order...' : `Place Order • ${formatCurrency(cartTotal)}`}
                  </button>

                  <p className="text-[11px] text-[#64748B] flex items-center justify-center gap-1.5 text-center">
                    <ShieldCheck className="w-3.5 h-3.5 text-[#16A34A] shrink-0" />
                    Demo payment mode — no real card or UPI account is charged.
                  </p>
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {/* OVERVIEW TAB */}
      {activeTab === 'overview' && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <StatCard label="Total Orders" value={orders.length} icon={ShoppingBag} tone="primary" />
            <StatCard label="Active Orders" value={activeOrders.length} icon={Clock} tone="warning" />
            <StatCard label="Completed" value={completedOrders.length} icon={PackageCheck} tone="success" />
            <StatCard label="Available Kitchens" value={restaurants.length} icon={Store} />
          </div>

          {selectedOrder ? (
            <div className="space-y-4">
              {selectedOrder.status === 'PLACED' && selectedOrder.paymentStatus !== 'SUCCEEDED' && (
                <div className="card p-4 bg-amber-50 border-amber-200 flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="font-bold text-sm text-[#172033]">
                      Payment pending for Order #{selectedOrder.id}
                    </p>
                    <p className="text-xs text-[#64748B]">
                      Confirm simulated payment ({formatCurrency(selectedOrder.totalAmount)}) so the
                      restaurant can accept your order.
                    </p>
                  </div>
                  <button
                    disabled={payingOrderId === selectedOrder.id}
                    onClick={() => handlePayOrder(selectedOrder.id)}
                    className="px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-emerald-700 text-white text-sm font-semibold inline-flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
                  >
                    <CreditCard className="w-4 h-4" />
                    {payingOrderId === selectedOrder.id
                      ? 'Processing...'
                      : `Pay ${formatCurrency(selectedOrder.totalAmount)}`}
                  </button>
                </div>
              )}
              <LiveTrackingPanel order={selectedOrder} />
            </div>
          ) : (
            <EmptyState
              icon={ShoppingBag}
              title="No orders placed yet"
              description="Browse our Pune restaurants and place your first order."
              actionLabel="Browse Restaurants"
              onAction={() => setActiveTab('restaurants')}
            />
          )}
        </div>
      )}

      {/* MY ORDERS TAB */}
      {activeTab === 'orders' && (
        <div className="space-y-4">
          {orders.length === 0 ? (
            <EmptyState
              icon={ShoppingBag}
              title="No orders yet"
              description="When you place an order, you can pay, track live GPS, or cancel here."
              actionLabel="Order Food"
              onAction={() => setActiveTab('restaurants')}
            />
          ) : (
            orders.map((o) => (
              <div key={o.id} className="card p-5 flex flex-col md:flex-row md:items-center justify-between gap-4">
                <div className="space-y-1.5 min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-extrabold text-[#172033]">Order #{o.id}</span>
                    <OrderStatusBadge status={o.status} />
                    <PaymentStatusBadge status={o.paymentStatus} />
                  </div>
                  <p className="text-sm font-medium text-[#172033]">
                    {formatDisplayRestaurantName(o.restaurantName)}
                  </p>
                  <p className="text-xs text-[#64748B]">
                    {o.items.map((i) => `${i.quantity}x ${i.name}`).join(', ')}
                  </p>
                  <p className="text-xs text-[#64748B]">
                    {formatTime(o.createdAt)}
                    {o.deliveryAddress ? ` • ${o.deliveryAddress}` : ''}
                    {o.riderId ? ` • Delivery Partner: ${formatDisplayRiderName(o.riderName)}` : ''}
                  </p>
                </div>

                <div className="flex flex-wrap items-center gap-3 shrink-0">
                  <span className="text-lg font-extrabold text-[#172033]">
                    {formatCurrency(o.totalAmount)}
                  </span>
                  {o.status === 'PLACED' && o.paymentStatus !== 'SUCCEEDED' && (
                    <button
                      disabled={payingOrderId === o.id}
                      onClick={() => handlePayOrder(o.id)}
                      className="px-3.5 py-2 rounded-xl bg-[#16A34A] hover:bg-emerald-700 text-white text-xs font-bold inline-flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
                    >
                      <CreditCard className="w-3.5 h-3.5" />
                      {payingOrderId === o.id ? 'Paying...' : 'Pay Now'}
                    </button>
                  )}
                  <button
                    onClick={() => {
                      setSelectedOrderId(o.id);
                      setActiveTab('tracking');
                    }}
                    className="px-3.5 py-2 rounded-xl bg-red-50 hover:bg-[#E53935] text-[#E53935] hover:text-white text-xs font-bold transition-colors cursor-pointer"
                  >
                    Track Live
                  </button>
                  {['PLACED', 'ACCEPTED', 'READY'].includes(o.status) && (
                    <button
                      onClick={() => setCancelTargetId(o.id)}
                      className="px-3 py-2 rounded-xl border border-slate-200 text-xs font-semibold text-[#64748B] hover:text-[#B71C1C] hover:border-red-200 cursor-pointer"
                    >
                      Cancel
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* LIVE TRACKING TAB */}
      {activeTab === 'tracking' && (
        <div className="space-y-4">
          {orders.length > 0 && (
            <div className="flex flex-wrap gap-2">
              {orders.map((o) => (
                <button
                  key={o.id}
                  onClick={() => setSelectedOrderId(o.id)}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                    selectedOrder?.id === o.id
                      ? 'bg-[#E53935] text-white border-[#E53935]'
                      : 'bg-white text-[#172033] border-slate-200 hover:bg-slate-50'
                  }`}
                >
                  Order #{o.id} ({o.status})
                </button>
              ))}
            </div>
          )}
          {selectedOrder ? (
            <div className="space-y-4">
              {selectedOrder.status === 'PLACED' && selectedOrder.paymentStatus !== 'SUCCEEDED' && (
                <div className="card p-4 bg-amber-50 border-amber-200 flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="font-bold text-sm text-[#172033]">
                      Payment pending for Order #{selectedOrder.id}
                    </p>
                    <p className="text-xs text-[#64748B]">
                      Confirm simulated payment so the restaurant can accept your order.
                    </p>
                  </div>
                  <button
                    disabled={payingOrderId === selectedOrder.id}
                    onClick={() => handlePayOrder(selectedOrder.id)}
                    className="px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-emerald-700 text-white text-sm font-semibold inline-flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
                  >
                    <CreditCard className="w-4 h-4" />
                    {payingOrderId === selectedOrder.id
                      ? 'Processing...'
                      : `Pay ${formatCurrency(selectedOrder.totalAmount)}`}
                  </button>
                </div>
              )}
              <LiveTrackingPanel order={selectedOrder} />
            </div>
          ) : (
            <EmptyState
              icon={MapPin}
              title="No active delivery to track"
              description="Place an order to watch live SSE status updates, rider GPS coordinates, and ETA."
              actionLabel="Order Food"
              onAction={() => setActiveTab('restaurants')}
            />
          )}
        </div>
      )}

      {/* AI SUPPORT TAB */}
      {activeTab === 'support' && <AiSupportChat orders={orders} />}

      {/* PROFILE TAB */}
      {activeTab === 'profile' && <ProfilePage />}

      <ConfirmModal
        open={cancelTargetId !== null}
        title="Cancel this order?"
        message={`Order #${cancelTargetId ?? ''} will be cancelled and any pending rider dispatch will stop immediately.`}
        confirmLabel="Yes, Cancel Order"
        onConfirm={handleConfirmCancel}
        onCancel={() => setCancelTargetId(null)}
      />
    </DashboardLayout>
  );
};
