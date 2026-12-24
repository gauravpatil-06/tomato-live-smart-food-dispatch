import React, { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowLeft, Eye, EyeOff, Flame, Loader2, ShieldCheck } from 'lucide-react';
import { toast } from 'sonner';
import { SmartImage } from '../../components/common/SmartImage';
import { getHomePathForRole, useAuth } from '../../context/AuthContext';
import type { UserRole } from '../../types';
import { extractErrorMessage } from '../../utils/format';
import { AUTH_IMAGE } from '../../utils/media';

const ROLES: { key: UserRole; label: string; hint: string }[] = [
  { key: 'CUSTOMER', label: 'Customer', hint: 'Order food & track live' },
  { key: 'RESTAURANT', label: 'Restaurant', hint: 'Manage orders & menu' },
  { key: 'RIDER', label: 'Rider', hint: 'Accept & deliver orders' },
  { key: 'ADMIN', label: 'Admin', hint: 'Platform operations' },
];

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialRole = (searchParams.get('role') as UserRole) || 'CUSTOMER';

  const [roleTab, setRoleTab] = useState<UserRole>(
    ROLES.some((r) => r.key === initialRole) ? initialRole : 'CUSTOMER'
  );
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const user = await login({ email, password });
      toast.success(`Welcome back, ${user.name}!`);
      navigate(getHomePathForRole(user.role), { replace: true });
    } catch (err) {
      const msg = extractErrorMessage(err, 'Invalid email or password');
      setError(msg);
      toast.error(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8FAFC] grid grid-cols-1 lg:grid-cols-2">
      {/* Left Visual Showcase */}
      <div className="hidden lg:flex relative flex-col justify-between p-10 bg-[#172033] text-white overflow-hidden">
        <SmartImage
          src={AUTH_IMAGE}
          alt="Delicious food platter"
          className="absolute inset-0 w-full h-full opacity-35"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#172033] via-[#172033]/60 to-transparent" />

        <Link to="/" className="relative z-10 inline-flex items-center gap-2.5">
          <div className="w-10 h-10 rounded-xl bg-[#E53935] text-white flex items-center justify-center shadow-lg">
            <Flame className="w-5 h-5" />
          </div>
          <span className="text-xl font-extrabold tracking-tight">
            TOMATO <span className="text-[#E53935]">LIVE</span>
          </span>
        </Link>

        <div className="relative z-10 max-w-md space-y-4">
          <h2 className="text-3xl font-extrabold leading-tight">
            Every order tracked from kitchen flame to doorstep.
          </h2>
          <p className="text-sm text-slate-300 leading-relaxed">
            Sign in to order from Pune&apos;s neighborhood kitchens, manage restaurant operations,
            or deliver meals with live GPS tracking and instant status updates.
          </p>
          <div className="flex items-center gap-2 text-xs text-emerald-300 font-medium">
            <ShieldCheck className="w-4 h-4" />
            Secure role-based sign-in for every account
          </div>
        </div>
      </div>

      {/* Right Form */}
      <div className="flex items-center justify-center p-6 sm:p-10">
        <div className="w-full max-w-md card p-7 sm:p-8 space-y-6">
          <div className="flex items-center justify-between gap-2">
            <Link
              to="/"
              className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#64748B] hover:text-[#172033] transition-colors"
            >
              <ArrowLeft className="w-4 h-4" />
              Back to Home
            </Link>
            <Link to="/" className="lg:hidden inline-flex items-center gap-2">
              <div className="w-8 h-8 rounded-lg bg-[#E53935] text-white flex items-center justify-center">
                <Flame className="w-4 h-4" />
              </div>
              <span className="text-base font-extrabold text-[#172033]">
                TOMATO <span className="text-[#E53935]">LIVE</span>
              </span>
            </Link>
          </div>

          <div>
            <h1 className="text-2xl font-bold text-[#172033]">Welcome back</h1>
            <p className="text-sm text-[#64748B] mt-1">
              Sign in to continue to your Tomato Live portal
            </p>
          </div>

          {/* Role helper selector (actual role is strictly determined by backend JWT) */}
          <div className="grid grid-cols-4 gap-1.5 p-1 rounded-xl bg-slate-100">
            {ROLES.map((r) => (
              <button
                key={r.key}
                type="button"
                onClick={() => setRoleTab(r.key)}
                className={`py-2 px-1 rounded-lg text-xs font-semibold transition-all cursor-pointer ${
                  roleTab === r.key
                    ? 'bg-white text-[#E53935] shadow-sm'
                    : 'text-[#64748B] hover:text-[#172033]'
                }`}
              >
                {r.label}
              </button>
            ))}
          </div>
          <p className="text-xs text-[#64748B] -mt-3">
            {ROLES.find((r) => r.key === roleTab)?.hint} — your dashboard is routed automatically
            from your verified account role.
          </p>

          {error && (
            <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-sm text-[#B71C1C]">
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label className="block text-sm font-medium text-[#172033] mb-1.5">Email Address</label>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.in"
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-[#172033] mb-1.5">Password</label>
              <div className="relative">
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter your password"
                  className="w-full px-3.5 py-2.5 pr-10 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  aria-label="Toggle password visibility"
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B] hover:text-[#172033] cursor-pointer"
                >
                  {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              className="w-full py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white font-semibold text-sm flex items-center justify-center gap-2 shadow-sm transition-colors disabled:opacity-60 cursor-pointer"
            >
              {loading && <Loader2 className="w-4 h-4 animate-spin" />}
              Sign In
            </button>
          </form>

          <p className="text-center text-sm text-[#64748B]">
            New to Tomato Live?{' '}
            <Link to="/register" className="font-semibold text-[#E53935] hover:underline">
              Create an account
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
};
