import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Flame, LogOut, Menu, X } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useAuthenticatedAvatarUrl } from '../../hooks/useAuthenticatedAvatarUrl';

export interface NavItem {
  id: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}

interface DashboardLayoutProps {
  title: string;
  subtitle: string;
  navItems: NavItem[];
  activeTab: string;
  onTabChange: (id: string) => void;
  children: React.ReactNode;
}

export const DashboardLayout: React.FC<DashboardLayoutProps> = ({
  title,
  subtitle,
  navItems,
  activeTab,
  onTabChange,
  children,
}) => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = React.useState(false);
  const avatarBlobUrl = useAuthenticatedAvatarUrl(user?.avatarUrl);

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen bg-[#F8FAFC] flex flex-col lg:flex-row">
      {/* Mobile top bar */}
      <div className="lg:hidden bg-white border-b border-slate-200 px-4 py-3 flex items-center justify-between sticky top-0 z-30">
        <Link to="/" className="flex items-center gap-2">
          <div className="w-8 h-8 rounded-lg bg-[#E53935] text-white flex items-center justify-center">
            <Flame className="w-4 h-4" />
          </div>
          <span className="font-bold text-[#172033] tracking-tight">Tomato Live</span>
        </Link>
        <button
          onClick={() => setMobileOpen((v) => !v)}
          className="p-2 rounded-lg hover:bg-slate-100 text-[#172033]"
          aria-label="Toggle navigation"
        >
          {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
        </button>
      </div>

      {/* Sidebar */}
      <aside
        className={`${
          mobileOpen ? 'block' : 'hidden'
        } lg:flex lg:flex-col lg:w-64 bg-white border-r border-slate-200 lg:sticky lg:top-0 lg:h-screen shrink-0 z-20`}
      >
        <div className="hidden lg:flex items-center gap-2.5 px-6 py-5 border-b border-slate-100">
          <Link to="/" className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-[#E53935] text-white flex items-center justify-center shadow-sm">
              <Flame className="w-5 h-5" />
            </div>
            <div>
              <div className="font-extrabold text-[#172033] leading-none">TOMATO LIVE</div>
              <div className="text-[11px] font-medium text-[#64748B] mt-0.5">
                {user?.role} Portal
              </div>
            </div>
          </Link>
        </div>

        <nav className="p-4 flex-1 space-y-1">
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                onClick={() => {
                  onTabChange(item.id);
                  setMobileOpen(false);
                }}
                className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition-colors cursor-pointer ${
                  active
                    ? 'bg-red-50 text-[#E53935]'
                    : 'text-[#64748B] hover:bg-slate-50 hover:text-[#172033]'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                {item.label}
              </button>
            );
          })}
        </nav>

        <div className="p-4 border-t border-slate-100 space-y-3">
          <div className="px-3 py-2.5 rounded-xl bg-slate-50 flex items-center gap-2.5">
            {avatarBlobUrl ? (
              <img
                src={avatarBlobUrl}
                alt={user?.name || 'User'}
                className="w-9 h-9 rounded-full object-cover border border-slate-200 shrink-0"
              />
            ) : (
              <div className="w-9 h-9 rounded-full bg-red-100 text-[#B71C1C] font-bold text-xs flex items-center justify-center shrink-0">
                {(user?.name || 'U')
                  .split(' ')
                  .map((p) => p[0])
                  .filter(Boolean)
                  .slice(0, 2)
                  .join('')
                  .toUpperCase()}
              </div>
            )}
            <div className="min-w-0">
              <p className="text-sm font-semibold text-[#172033] truncate">{user?.name}</p>
              <p className="text-xs text-[#64748B] truncate">{user?.email}</p>
              <span className="inline-block mt-1 text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded bg-red-100 text-[#B71C1C]">
                {user?.role} #{user?.id}
              </span>
            </div>
          </div>
          <button
            onClick={handleLogout}
            className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-xl border border-slate-200 text-sm font-medium text-[#172033] hover:bg-red-50 hover:border-red-200 hover:text-[#B71C1C] transition-colors cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            Logout
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 min-w-0 p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto w-full">
        <header className="mb-6">
          <h1 className="text-2xl font-bold text-[#172033]">{title}</h1>
          <p className="text-sm text-[#64748B] mt-1">{subtitle}</p>
        </header>
        {children}
      </main>
    </div>
  );
};
