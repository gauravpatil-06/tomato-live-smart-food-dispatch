import React from 'react';
import type { LucideIcon } from 'lucide-react';

interface StatCardProps {
  label: string;
  value: string | number;
  subtitle?: string;
  icon: LucideIcon;
  tone?: 'default' | 'primary' | 'success' | 'warning';
}

export const StatCard: React.FC<StatCardProps> = ({
  label,
  value,
  subtitle,
  icon: Icon,
  tone = 'default',
}) => {
  const iconStyles = {
    default: 'bg-slate-100 text-slate-700',
    primary: 'bg-red-50 text-[#E53935]',
    success: 'bg-emerald-50 text-[#16A34A]',
    warning: 'bg-amber-50 text-[#F59E0B]',
  }[tone];

  return (
    <div className="card p-5 flex items-start justify-between gap-4">
      <div>
        <p className="text-sm font-medium text-[#64748B]">{label}</p>
        <p className="text-2xl font-bold text-[#172033] mt-1">{value}</p>
        {subtitle && <p className="text-xs text-[#64748B] mt-1">{subtitle}</p>}
      </div>
      <div className={`p-2.5 rounded-xl shrink-0 ${iconStyles}`}>
        <Icon className="w-5 h-5" />
      </div>
    </div>
  );
};
