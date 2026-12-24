import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  CreditCard,
  IndianRupee,
  LayoutDashboard,
  RefreshCw,
  ShoppingBag,
  Truck,
  User,
  Users,
  XCircle,
} from 'lucide-react';
import { ProfilePage } from '../profile/ProfilePage';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { toast } from 'sonner';
import { StatCard } from '../../components/common/StatCard';
import { OrderStatusBadge } from '../../components/common/StatusBadge';
import { CardSkeleton } from '../../components/common/UiFeedback';
import { DashboardLayout, type NavItem } from '../../components/layout/DashboardLayout';
import { adminService, type HealthResponse } from '../../services/adminService';
import type { AdminOverviewResponse } from '../../types';
import { extractErrorMessage, formatCurrency, formatTime } from '../../utils/format';

const NAV_ITEMS: NavItem[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'orders', label: 'Order Monitor', icon: ShoppingBag },
  { id: 'riders', label: 'Rider Fleet', icon: Truck },
  { id: 'payments', label: 'Payment Events', icon: CreditCard },
  { id: 'profile', label: 'Profile', icon: User },
];

const PIE_COLORS = ['#64748B', '#2563EB', '#F59E0B', '#9333EA', '#16A34A', '#E53935'];

type AccountType = 'SEEDED' | 'REGISTERED' | 'EVALUATION' | 'VERIFICATION';

const ACCOUNT_BADGE_META: Record<AccountType, { label: string; className: string }> = {
  SEEDED: {
    label: 'Seeded',
    className: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  },
  REGISTERED: {
    label: 'Registered',
    className: 'bg-blue-50 text-blue-700 border-blue-200',
  },
  EVALUATION: {
    label: 'Evaluation',
    className: 'bg-amber-50 text-amber-800 border-amber-200',
  },
  VERIFICATION: {
    label: 'Verification',
    className: 'bg-purple-50 text-purple-700 border-purple-200',
  },
};

const AccountTypeBadge: React.FC<{ type?: AccountType }> = ({ type }) => {
  if (!type) return null;
  const meta = ACCOUNT_BADGE_META[type];
  return (
    <span
      className={`text-[10px] font-bold px-2 py-0.5 rounded-full border whitespace-nowrap ${meta.className}`}
    >
      {meta.label}
    </span>
  );
};

export const AdminDashboard: React.FC = () => {
  const [activeTab, setActiveTab] = useState('overview');
  const [overview, setOverview] = useState<AdminOverviewResponse | null>(null);
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [loading, setLoading] = useState(true);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [ov, hl] = await Promise.all([
        adminService.getOverview(),
        adminService.getHealth(),
      ]);
      setOverview(ov);
      setHealth(hl);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to load admin overview'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const statusData = overview
    ? Object.entries(overview.statusDistribution).map(([name, value]) => ({
        name: name.replace('_', ' '),
        value,
      }))
    : [];

  const recentPaidRevenue = overview
    ? overview.recentOrders
        .filter((o) => o.paymentStatus === 'SUCCEEDED' && o.status !== 'CANCELLED')
        .reduce((sum, o) => sum + Number(o.totalAmount || 0), 0)
    : 0;

  return (
    <DashboardLayout
      title="Admin Operations Console"
      subtitle="Real-time MongoDB Atlas metrics across users, orders, fleet capacity, dispatch health, and webhooks."
      navItems={NAV_ITEMS}
      activeTab={activeTab}
      onTabChange={setActiveTab}
    >
      <div className="flex flex-wrap items-center justify-between gap-3 mb-5">
        <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-white border border-slate-200 text-xs font-semibold shadow-sm">
          <Activity
            className={`w-3.5 h-3.5 ${
              health?.status === 'UP' ? 'text-[#16A34A]' : 'text-[#E53935]'
            }`}
          />
          System Health: {health?.status ?? 'Checking...'}
          {overview?.database && (
            <span className="text-[#64748B]">• Atlas DB: {overview.database}</span>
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

      {activeTab === 'profile' ? (
        <ProfilePage />
      ) : !overview ? (
        <CardSkeleton count={4} />
      ) : (
        <>
          {activeTab === 'overview' && (
            <div className="space-y-6">
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <StatCard
                  label="Total Users"
                  value={overview.totalUsers}
                  subtitle={
                    overview.accountBreakdown
                      ? `${overview.accountBreakdown.SEEDED} seeded • ${overview.accountBreakdown.REGISTERED} registered`
                      : undefined
                  }
                  icon={Users}
                />
                <StatCard
                  label="Total Orders"
                  value={overview.totalOrders}
                  subtitle={`${overview.activeOrders} active (${overview.evaluationOrdersCount ?? 0} eval • ${overview.verificationOrdersCount ?? 0} verify)`}
                  icon={ShoppingBag}
                  tone="primary"
                />
                <StatCard
                  label="Completed Deliveries"
                  value={overview.completedDeliveries}
                  icon={CheckCircle2}
                  tone="success"
                />
                <StatCard
                  label="Recent Paid Revenue"
                  value={formatCurrency(recentPaidRevenue)}
                  subtitle="Last 10 orders (incl. all accounts)"
                  icon={IndianRupee}
                  tone="success"
                />
              </div>

              {overview.accountBreakdown && (
                <div className="card p-4 flex flex-wrap items-center justify-between gap-3 text-xs">
                  <span className="font-bold text-[#172033]">
                    Account Breakdown (All {overview.totalUsers} Atlas users included):
                  </span>
                  <div className="flex flex-wrap items-center gap-3">
                    <span className="inline-flex items-center gap-1.5 text-[#172033] font-semibold">
                      <AccountTypeBadge type="SEEDED" /> {overview.accountBreakdown.SEEDED}
                    </span>
                    <span className="inline-flex items-center gap-1.5 text-[#172033] font-semibold">
                      <AccountTypeBadge type="REGISTERED" /> {overview.accountBreakdown.REGISTERED}
                    </span>
                    <span className="inline-flex items-center gap-1.5 text-[#172033] font-semibold">
                      <AccountTypeBadge type="EVALUATION" /> {overview.accountBreakdown.EVALUATION}
                    </span>
                    <span className="inline-flex items-center gap-1.5 text-[#172033] font-semibold">
                      <AccountTypeBadge type="VERIFICATION" />{' '}
                      {overview.accountBreakdown.VERIFICATION}
                    </span>
                  </div>
                </div>
              )}

              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <StatCard
                  label="Available Riders"
                  value={overview.availableRiders}
                  subtitle={`${overview.busyRiders} busy • ${overview.totalRiders} total`}
                  icon={Truck}
                  tone="success"
                />
                <StatCard
                  label="Pending Rider Offers"
                  value={overview.pendingOffersCount}
                  icon={Activity}
                  tone="warning"
                />
                <StatCard
                  label="Assigned Deliveries"
                  value={overview.assignedDeliveries}
                  subtitle={`${overview.unassignedReadyOrders} unassigned READY`}
                  icon={Truck}
                  tone="primary"
                />
                <StatCard
                  label="Failed Dispatches"
                  value={overview.failedDispatchAttempts}
                  subtitle={`${overview.paymentEventsCount} webhook events`}
                  icon={XCircle}
                  tone="warning"
                />
              </div>

              <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
                <div className="card p-5">
                  <h3 className="font-bold text-[#172033] mb-4">Order Status Distribution</h3>
                  <div className="h-64">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={statusData}>
                        <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                        <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#64748B' }} />
                        <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                        <Tooltip />
                        <Bar dataKey="value" fill="#E53935" radius={[8, 8, 0, 0]} />
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>

                <div className="card p-5">
                  <h3 className="font-bold text-[#172033] mb-4">Status Mix</h3>
                  <div className="h-64">
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie
                          data={statusData.filter((d) => d.value > 0)}
                          dataKey="value"
                          nameKey="name"
                          outerRadius={90}
                          label
                        >
                          {statusData.map((_, idx) => (
                            <Cell key={idx} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                          ))}
                        </Pie>
                        <Tooltip />
                      </PieChart>
                    </ResponsiveContainer>
                  </div>
                </div>
              </div>
            </div>
          )}

          {(activeTab === 'overview' || activeTab === 'orders') && (
            <div className={`card overflow-hidden ${activeTab === 'overview' ? 'mt-6' : ''}`}>
              <div className="px-5 py-4 border-b border-slate-200">
                <h3 className="font-bold text-[#172033]">Recent Orders</h3>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 border-b border-slate-200 text-left text-xs font-semibold text-[#64748B] uppercase">
                    <tr>
                      <th className="px-5 py-3">Order</th>
                      <th className="px-5 py-3">Customer</th>
                      <th className="px-5 py-3">Restaurant</th>
                      <th className="px-5 py-3">Rider</th>
                      <th className="px-5 py-3">Type</th>
                      <th className="px-5 py-3">Total</th>
                      <th className="px-5 py-3">Status</th>
                      <th className="px-5 py-3">Created</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {overview.recentOrders.map((o) => (
                      <tr key={o.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3 font-bold">#{o.id}</td>
                        <td className="px-5 py-3">
                          <div className="font-medium text-[#172033]">
                            {o.customerName || `Account #${o.customerId}`}
                          </div>
                          <div className="text-[11px] text-[#64748B]">ID #{o.customerId}</div>
                        </td>
                        <td className="px-5 py-3 text-[#64748B]">
                          {o.restaurantName || `#${o.restaurantId}`}
                        </td>
                        <td className="px-5 py-3 text-[#64748B]">
                          {o.riderId ? o.riderName || `#${o.riderId}` : '—'}
                        </td>
                        <td className="px-5 py-3">
                          <AccountTypeBadge type={overview.orderAccountTypes?.[String(o.id)]} />
                        </td>
                        <td className="px-5 py-3 font-semibold">{formatCurrency(o.totalAmount)}</td>
                        <td className="px-5 py-3">
                          <OrderStatusBadge status={o.status} />
                        </td>
                        <td className="px-5 py-3 text-[#64748B] whitespace-nowrap">
                          {formatTime(o.createdAt)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {activeTab === 'riders' && (
            <div className="card overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 border-b border-slate-200 text-left text-xs font-semibold text-[#64748B] uppercase">
                    <tr>
                      <th className="px-5 py-3">Rider</th>
                      <th className="px-5 py-3">Account Type</th>
                      <th className="px-5 py-3">Status</th>
                      <th className="px-5 py-3">Capacity</th>
                      <th className="px-5 py-3">Coordinates</th>
                      <th className="px-5 py-3">Last Update</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {overview.riderActivity.map((r) => (
                      <tr key={r.riderId} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3">
                          <div className="font-semibold text-[#172033]">
                            {r.name} (#{r.riderId})
                          </div>
                          {r.email && (
                            <div className="text-[11px] text-[#64748B]">{r.email}</div>
                          )}
                        </td>
                        <td className="px-5 py-3">
                          <AccountTypeBadge type={r.accountType} />
                        </td>
                        <td className="px-5 py-3">
                          <span
                            className={`text-xs font-bold px-2.5 py-0.5 rounded-full border ${
                              r.online
                                ? 'bg-emerald-50 text-[#16A34A] border-emerald-200'
                                : 'bg-slate-100 text-[#64748B] border-slate-200'
                            }`}
                          >
                            {r.online ? 'ONLINE' : 'OFFLINE'}
                          </span>
                        </td>
                        <td className="px-5 py-3 text-[#64748B]">
                          {r.activeAssignments} / {r.capacity}
                        </td>
                        <td className="px-5 py-3 text-[#64748B]">
                          {r.lat != null && r.lng != null
                            ? `${r.lat.toFixed(4)}, ${r.lng.toFixed(4)}`
                            : 'Unavailable'}
                        </td>
                        <td className="px-5 py-3 text-[#64748B]">
                          {formatTime(r.lastUpdatedAt)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {activeTab === 'payments' && (
            <div className="card overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 border-b border-slate-200 text-left text-xs font-semibold text-[#64748B] uppercase">
                    <tr>
                      <th className="px-5 py-3">Event ID</th>
                      <th className="px-5 py-3">Type</th>
                      <th className="px-5 py-3">Order</th>
                      <th className="px-5 py-3">Amount</th>
                      <th className="px-5 py-3">Status</th>
                      <th className="px-5 py-3">Received</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {overview.recentPaymentEvents.length === 0 ? (
                      <tr>
                        <td colSpan={6} className="px-5 py-8 text-center text-[#64748B]">
                          No payment webhook events received yet.
                        </td>
                      </tr>
                    ) : (
                      overview.recentPaymentEvents.map((ev) => (
                        <tr key={ev.eventId} className="hover:bg-slate-50/70">
                          <td className="px-5 py-3 font-mono text-xs">{ev.eventId}</td>
                          <td className="px-5 py-3 text-[#64748B]">{ev.eventType}</td>
                          <td className="px-5 py-3 font-semibold">#{ev.orderId}</td>
                          <td className="px-5 py-3 font-semibold">{formatCurrency(ev.amount)}</td>
                          <td className="px-5 py-3 text-xs font-bold">{ev.status}</td>
                          <td className="px-5 py-3 text-[#64748B]">{formatTime(ev.receivedAt)}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </DashboardLayout>
  );
};
