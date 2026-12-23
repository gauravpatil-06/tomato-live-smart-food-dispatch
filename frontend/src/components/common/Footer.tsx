import React from 'react';
import { Link } from 'react-router-dom';
import { Flame, Mail, MapPin, ShieldCheck } from 'lucide-react';

export const Footer: React.FC = () => (
  <footer className="bg-[#172033] text-slate-300 mt-auto">
    <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 grid grid-cols-1 md:grid-cols-4 gap-8">
      <div className="space-y-3 md:col-span-2">
        <Link to="/" className="inline-flex items-center gap-2.5">
          <div className="w-9 h-9 rounded-xl bg-[#E53935] text-white flex items-center justify-center">
            <Flame className="w-5 h-5" />
          </div>
          <span className="text-lg font-extrabold tracking-tight text-white">
            TOMATO <span className="text-[#E53935]">LIVE</span>
          </span>
        </Link>
        <p className="text-sm text-slate-400 max-w-md leading-relaxed">
          Fresh food delivery and real-time order tracking across Pune — connecting neighborhood
          kitchens, reliable delivery partners, and instant order support.
        </p>
        <div className="flex items-center gap-4 text-xs text-slate-400 pt-1">
          <span className="inline-flex items-center gap-1.5">
            <MapPin className="w-3.5 h-3.5 text-[#E53935]" /> Pune, India
          </span>
          <span className="inline-flex items-center gap-1.5">
            <Mail className="w-3.5 h-3.5 text-[#E53935]" /> support@tomatolive.in
          </span>
        </div>
      </div>

      <div>
        <h4 className="text-sm font-bold text-white mb-3">Platform</h4>
        <ul className="space-y-2 text-sm text-slate-400">
          <li><a href="#categories" className="hover:text-white transition-colors">Categories</a></li>
          <li><a href="#restaurants" className="hover:text-white transition-colors">Featured Kitchens</a></li>
          <li><a href="#how-it-works" className="hover:text-white transition-colors">How It Works</a></li>
          <li><a href="#why-us" className="hover:text-white transition-colors">Why Tomato Live</a></li>
        </ul>
      </div>

      <div>
        <h4 className="text-sm font-bold text-white mb-3">Portals</h4>
        <ul className="space-y-2 text-sm text-slate-400">
          <li><Link to="/login" className="hover:text-white transition-colors">Customer Login</Link></li>
          <li><Link to="/register" className="hover:text-white transition-colors">Register Account</Link></li>
          <li><Link to="/login?role=RESTAURANT" className="hover:text-white transition-colors">Partner Restaurant</Link></li>
          <li><Link to="/login?role=RIDER" className="hover:text-white transition-colors">Delivery Rider</Link></li>
        </ul>
      </div>
    </div>

    <div className="border-t border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 py-4 flex flex-col sm:flex-row items-center justify-between gap-2 text-xs text-slate-500">
        <span>© {new Date().getFullYear()} Tomato Live. Built for AccioJob India AI Open Round 2.</span>
        <span className="inline-flex items-center gap-1.5">
          <ShieldCheck className="w-3.5 h-3.5 text-[#16A34A]" />
          Payments in demo mode are simulated — no real card or UPI account is charged.
        </span>
      </div>
    </div>
  </footer>
);
