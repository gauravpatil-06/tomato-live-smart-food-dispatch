import React from 'react';
import type { LucideIcon } from 'lucide-react';
import { AlertTriangle, X } from 'lucide-react';

export const VegBadge: React.FC<{ isNonVeg: boolean }> = ({ isNonVeg }) => (
  <span
    title={isNonVeg ? 'Non-Vegetarian' : 'Vegetarian'}
    className={`inline-flex items-center justify-center w-4 h-4 rounded-[4px] border-[1.5px] shrink-0 ${
      isNonVeg ? 'border-red-700' : 'border-emerald-700'
    }`}
  >
    <span
      className={`w-2 h-2 rounded-full ${isNonVeg ? 'bg-red-700' : 'bg-emerald-700'}`}
    />
  </span>
);

export const CardSkeleton: React.FC<{ count?: number }> = ({ count = 4 }) => (
  <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
    {Array.from({ length: count }).map((_, i) => (
      <div key={i} className="card p-5 space-y-3">
        <div className="skeleton h-4 w-24 rounded-lg" />
        <div className="skeleton h-7 w-16 rounded-lg" />
        <div className="skeleton h-3 w-32 rounded-lg" />
      </div>
    ))}
  </div>
);

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
}

export const EmptyState: React.FC<EmptyStateProps> = ({
  icon: Icon,
  title,
  description,
  actionLabel,
  onAction,
}) => (
  <div className="card p-10 text-center flex flex-col items-center">
    <div className="w-12 h-12 rounded-2xl bg-red-50 text-[#E53935] flex items-center justify-center mb-3">
      <Icon className="w-6 h-6" />
    </div>
    <h3 className="font-bold text-[#172033] text-base">{title}</h3>
    <p className="text-sm text-[#64748B] mt-1 max-w-md">{description}</p>
    {actionLabel && onAction && (
      <button
        onClick={onAction}
        className="mt-5 px-5 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold transition-colors cursor-pointer"
      >
        {actionLabel}
      </button>
    )}
  </div>
);

interface ConfirmModalProps {
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  onConfirm: () => void;
  onCancel: () => void;
}

export const ConfirmModal: React.FC<ConfirmModalProps> = ({
  open,
  title,
  message,
  confirmLabel = 'Confirm',
  onConfirm,
  onCancel,
}) => {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-[2px] flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl shadow-xl border border-slate-200 max-w-sm w-full p-6 space-y-4">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-red-50 text-[#E53935]">
              <AlertTriangle className="w-5 h-5" />
            </div>
            <h3 className="font-bold text-[#172033]">{title}</h3>
          </div>
          <button
            onClick={onCancel}
            className="p-1 rounded-lg text-[#64748B] hover:bg-slate-100 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
        <p className="text-sm text-[#64748B] leading-relaxed">{message}</p>
        <div className="flex justify-end gap-2 pt-2">
          <button
            onClick={onCancel}
            className="px-4 py-2 rounded-xl border border-slate-200 text-sm font-semibold text-[#172033] hover:bg-slate-50 cursor-pointer"
          >
            Keep Order
          </button>
          <button
            onClick={onConfirm}
            className="px-4 py-2 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold cursor-pointer"
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
};
