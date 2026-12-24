import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Eye, EyeOff, Flame, Loader2, Store, Truck, User } from 'lucide-react';
import { toast } from 'sonner';
import { SmartImage } from '../../components/common/SmartImage';
import { getHomePathForRole, useAuth } from '../../context/AuthContext';
import type { UserRole } from '../../types';
import { extractErrorMessage } from '../../utils/format';
import { AUTH_IMAGE } from '../../utils/media';

type PublicRole = Exclude<UserRole, 'ADMIN'>;

const PUBLIC_ROLES: { key: PublicRole; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
  { key: 'CUSTOMER', label: 'Customer', icon: User },
  { key: 'RESTAURANT', label: 'Restaurant', icon: Store },
  { key: 'RIDER', label: 'Rider', icon: Truck },
];

export const RegisterPage: React.FC = () => {
  const { signup } = useAuth();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [role, setRole] = useState<PublicRole>('CUSTOMER');
  const [riderCapacity, setRiderCapacity] = useState(2);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const user = await signup({
        name,
        email,
        password,
        role,
        riderCapacity: role === 'RIDER' ? riderCapacity : undefined,
      });
      toast.success('Account created successfully!');
      navigate(getHomePathForRole(user.role), { replace: true });
    } catch (err) {
      const msg = extractErrorMessage(err, 'Registration failed');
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
          alt="Fresh restaurant meals"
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

        <div className="relative z-10 max-w-md space-y-3">
          <h2 className="text-3xl font-extrabold leading-tight">
            Join customers, local kitchens &amp; riders on one live network.
          </h2>
          <p className="text-sm text-slate-300 leading-relaxed">
            Create a Customer, Restaurant, or Rider account to start ordering, publishing menus, or
            delivering meals with live tracking across your city.
          </p>
        </div>
      </div>

      {/* Right Form */}
      <div className="flex items-center justify-center p-6 sm:p-10">
        <div className="w-full max-w-md card p-7 sm:p-8 space-y-5">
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
            <h1 className="text-2xl font-bold text-[#172033]">Create your account</h1>
            <p className="text-sm text-[#64748B] mt-1">
              Get started in seconds — choose your role below
            </p>
          </div>

          {error && (
            <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-sm text-[#B71C1C]">
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-3 gap-2">
              {PUBLIC_ROLES.map(({ key, label, icon: Icon }) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => setRole(key)}
                  className={`py-2.5 px-2 rounded-xl border text-xs font-semibold flex flex-col items-center gap-1 transition-all cursor-pointer ${
                    role === key
                      ? 'bg-red-50 border-[#E53935] text-[#B71C1C] shadow-sm'
                      : 'bg-white border-slate-200 text-[#64748B] hover:border-slate-300'
                  }`}
                >
                  <Icon className="w-4 h-4" />
                  {label}
                </button>
              ))}
            </div>

            <div>
              <label className="block text-sm font-medium text-[#172033] mb-1.5">
                {role === 'RESTAURANT' ? 'Restaurant Name' : 'Full Name'}
              </label>
              <input
                type="text"
                required
                minLength={2}
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder={role === 'RESTAURANT' ? 'Spice Villa Kitchen' : 'Asha Kulkarni'}
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
              />
            </div>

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
              <label className="block text-sm font-medium text-[#172033] mb-1.5">
                Password (min 8 characters)
              </label>
              <div className="relative">
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Create a strong password"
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

            {role === 'RIDER' && (
              <div>
                <label className="block text-sm font-medium text-[#172033] mb-1.5">
                  Max Concurrent Deliveries
                </label>
                <input
                  type="number"
                  min={1}
                  max={20}
                  value={riderCapacity}
                  onChange={(e) => setRiderCapacity(Number(e.target.value))}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
                />
              </div>
            )}

            <button
              type="submit"
              disabled={loading}
              className="w-full py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white font-semibold text-sm flex items-center justify-center gap-2 shadow-sm transition-colors disabled:opacity-60 cursor-pointer"
            >
              {loading && <Loader2 className="w-4 h-4 animate-spin" />}
              Create {role.charAt(0) + role.slice(1).toLowerCase()} Account
            </button>
          </form>

          <p className="text-center text-sm text-[#64748B]">
            Already have an account?{' '}
            <Link to="/login" className="font-semibold text-[#E53935] hover:underline">
              Sign in
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
};
