import React from 'react';
import { Check, Circle, XCircle } from 'lucide-react';
import type { OrderStatus } from '../../types';

const FLOW: OrderStatus[] = ['PLACED', 'ACCEPTED', 'READY', 'PICKED_UP', 'DELIVERED'];

export const OrderTimeline: React.FC<{ status: OrderStatus }> = ({ status }) => {
  if (status === 'CANCELLED') {
    return (
      <div className="flex items-center gap-2.5 p-3 rounded-xl bg-red-50 border border-red-200 text-[#B71C1C] text-sm font-medium">
        <XCircle className="w-5 h-5 shrink-0" />
        This order was cancelled.
      </div>
    );
  }

  const currentIdx = FLOW.indexOf(status);

  return (
    <div className="flex items-center justify-between gap-2 overflow-x-auto py-2">
      {FLOW.map((step, idx) => {
        const done = idx < currentIdx || status === 'DELIVERED';
        const active = idx === currentIdx && status !== 'DELIVERED';
        return (
          <React.Fragment key={step}>
            <div className="flex flex-col items-center min-w-[76px]">
              <div
                className={`w-8 h-8 rounded-full flex items-center justify-center border-2 transition-colors ${
                  done
                    ? 'bg-[#16A34A] border-[#16A34A] text-white'
                    : active
                    ? 'bg-[#E53935] border-[#E53935] text-white'
                    : 'bg-white border-slate-300 text-slate-400'
                }`}
              >
                {done ? <Check className="w-4 h-4" /> : <Circle className="w-3 h-3 fill-current" />}
              </div>
              <span
                className={`text-[11px] font-semibold mt-1.5 text-center ${
                  done || active ? 'text-[#172033]' : 'text-[#64748B]'
                }`}
              >
                {step.replace('_', ' ')}
              </span>
            </div>
            {idx < FLOW.length - 1 && (
              <div
                className={`flex-1 h-0.5 min-w-[16px] ${
                  idx < currentIdx ? 'bg-[#16A34A]' : 'bg-slate-200'
                }`}
              />
            )}
          </React.Fragment>
        );
      })}
    </div>
  );
};
