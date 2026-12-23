import React, { useState } from 'react';
import { Bot, Loader2, Send } from 'lucide-react';
import { supportService } from '../../services/supportService';
import type { OrderResponse, SupportAskResponse } from '../../types';
import { extractErrorMessage } from '../../utils/format';

interface Message {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  meta?: SupportAskResponse;
}

const SUGGESTIONS = [
  'Where is my order?',
  'Why is my order late?',
  'Has my rider been assigned?',
  'What is my current order status?',
];

export const AiSupportChat: React.FC<{ orders: OrderResponse[] }> = ({ orders }) => {
  const [selectedOrderId, setSelectedOrderId] = useState<number | ''>(orders[0]?.id ?? '');
  const [question, setQuestion] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);

  const effectiveOrderId =
    selectedOrderId !== '' ? selectedOrderId : orders.length > 0 ? orders[0].id : '';

  const sendQuestion = async (text: string) => {
    const trimmed = text.trim();
    if (!trimmed || effectiveOrderId === '') {
      return;
    }

    setError(null);
    setLoading(true);
    setQuestion('');
    setMessages((prev) => [
      ...prev,
      { id: `u-${Date.now()}`, role: 'user', text: trimmed },
    ]);

    try {
      const resp = await supportService.ask(Number(effectiveOrderId), trimmed);
      setMessages((prev) => [
        ...prev,
        {
          id: `a-${Date.now()}`,
          role: 'assistant',
          text: resp.answer,
          meta: resp,
        },
      ]);
    } catch (err) {
      const msg = extractErrorMessage(err, 'Could not reach AI support service');
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="card p-5 flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="w-9 h-9 rounded-xl bg-red-50 text-[#E53935] flex items-center justify-center">
            <Bot className="w-5 h-5" />
          </div>
          <div>
            <h3 className="font-bold text-[#172033]">AI Order Support</h3>
            <p className="text-xs text-[#64748B]">
              Answers grounded strictly in your live order details
            </p>
          </div>
        </div>

        <select
          value={effectiveOrderId}
          onChange={(e) => setSelectedOrderId(e.target.value ? Number(e.target.value) : '')}
          className="px-3 py-2 rounded-xl border border-slate-200 bg-white text-sm text-[#172033] focus:outline-none focus:ring-2 focus:ring-[#E53935]/30"
        >
          {orders.length === 0 ? (
            <option value="">No orders available</option>
          ) : (
            orders.map((o) => (
              <option key={o.id} value={o.id}>
                Order #{o.id} ({o.status})
              </option>
            ))
          )}
        </select>
      </div>

      <div className="flex flex-wrap gap-2">
        {SUGGESTIONS.map((s) => (
          <button
            key={s}
            disabled={loading || effectiveOrderId === ''}
            onClick={() => sendQuestion(s)}
            className="text-xs font-medium px-3 py-1.5 rounded-full bg-slate-100 text-[#172033] hover:bg-red-50 hover:text-[#B71C1C] transition-colors disabled:opacity-50 cursor-pointer"
          >
            {s}
          </button>
        ))}
      </div>

      <div className="min-h-[240px] max-h-[380px] overflow-y-auto rounded-xl bg-slate-50 border border-slate-100 p-4 space-y-3">
        {messages.length === 0 ? (
          <p className="text-sm text-[#64748B] text-center py-12">
            Select an order and ask a question about delivery status, payment, or ETA.
          </p>
        ) : (
          messages.map((m) => (
            <div
              key={m.id}
              className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}
            >
              <div
                className={`max-w-[85%] rounded-2xl px-4 py-2.5 text-sm ${
                  m.role === 'user'
                    ? 'bg-[#E53935] text-white'
                    : 'bg-white border border-slate-200 text-[#172033]'
                }`}
              >
                <p className="leading-relaxed whitespace-pre-wrap">{m.text}</p>
                {m.meta && (
                  <div className="mt-2 pt-2 border-t border-slate-100 flex flex-wrap gap-2 text-[11px] text-[#64748B]">
                    <span>Source: {m.meta.source}</span>
                    <span>•</span>
                    <span>Delay: {m.meta.delayReason}</span>
                    {m.meta.etaMinutes != null && (
                      <>
                        <span>•</span>
                        <span>ETA: {m.meta.etaMinutes} min</span>
                      </>
                    )}
                  </div>
                )}
              </div>
            </div>
          ))
        )}
        {loading && (
          <div className="flex items-center gap-2 text-sm text-[#64748B]">
            <Loader2 className="w-4 h-4 animate-spin text-[#E53935]" />
            Checking live order state...
          </div>
        )}
      </div>

      {error && (
        <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-sm text-[#B71C1C]">
          {error}
        </div>
      )}

      <form
        onSubmit={(e) => {
          e.preventDefault();
          sendQuestion(question);
        }}
        className="flex gap-2"
      >
        <input
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          disabled={loading || effectiveOrderId === ''}
          placeholder="Ask about your order..."
          className="flex-1 px-4 py-2.5 rounded-xl border border-slate-200 bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 disabled:opacity-60"
        />
        <button
          type="submit"
          disabled={loading || !question.trim() || effectiveOrderId === ''}
          className="px-4 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white font-semibold text-sm flex items-center gap-1.5 transition-colors disabled:opacity-50 cursor-pointer"
        >
          <Send className="w-4 h-4" />
          Ask
        </button>
      </form>
    </div>
  );
};
