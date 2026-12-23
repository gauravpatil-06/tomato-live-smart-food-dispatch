import React, { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Bot,
  ChevronDown,
  Clock,
  Flame,
  MapPin,
  Navigation,
  Search,
  ShieldCheck,
  Sparkles,
  Star,
  Store,
  Timer,
  Truck,
} from 'lucide-react';
import { Footer } from '../components/common/Footer';
import { SmartImage } from '../components/common/SmartImage';
import { CardSkeleton, EmptyState, VegBadge } from '../components/common/UiFeedback';
import { getHomePathForRole, useAuth } from '../context/AuthContext';
import { orderService } from '../services/orderService';
import type { MenuItemDto, RestaurantDto } from '../types';
import { formatCurrency } from '../utils/format';
import {
  CATEGORY_IMAGES,
  HERO_IMAGE,
  POPULAR_CATEGORIES,
  PUNE_AREAS,
  getFoodImage,
  getRestaurantImage,
  isNonVegItem,
} from '../utils/media';

const SAMPLE_TESTIMONIALS = [
  {
    name: 'Aditi G.',
    area: 'Koregaon Park',
    text: 'Seeing the rider status update live right as the kitchen finishes preparing makes ordering dinner effortless.',
  },
  {
    name: 'Rahul V.',
    area: 'FC Road',
    text: 'Clear checkout totals and instant updates from payment confirmation through restaurant acceptance to delivery.',
  },
  {
    name: 'Sneha D.',
    area: 'Baner',
    text: 'The order assistant instantly pulls my live order status and ETA instead of giving generic replies.',
  },
];

interface DishWithRestaurant extends MenuItemDto {
  restaurantId: number;
  restaurantName: string;
}

export const LandingPage: React.FC = () => {
  const { isAuthenticated, user } = useAuth();
  const navigate = useNavigate();
  const [selectedArea, setSelectedArea] = useState(PUNE_AREAS[0]);
  const [query, setQuery] = useState('');
  const [restaurants, setRestaurants] = useState<RestaurantDto[]>([]);
  const [loadingCatalog, setLoadingCatalog] = useState(true);

  useEffect(() => {
    let active = true;
    orderService
      .listPublicRestaurants()
      .then((data) => {
        if (active) {
          setRestaurants(data);
        }
      })
      .catch(() => {
        if (active) {
          setRestaurants([]);
        }
      })
      .finally(() => {
        if (active) {
          setLoadingCatalog(false);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  // Derive popular dishes directly from live backend menus (exact names & INR prices).
  const popularDishes = useMemo<DishWithRestaurant[]>(() => {
    const picks: DishWithRestaurant[] = [];
    for (const rest of restaurants) {
      if (rest.menu && rest.menu.length > 0) {
        const first = rest.menu[0];
        picks.push({
          ...first,
          restaurantId: rest.id,
          restaurantName: rest.name,
        });
      }
    }
    return picks.slice(0, 4);
  }, [restaurants]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    if (isAuthenticated && user?.role === 'CUSTOMER') {
      navigate(`/customer?q=${encodeURIComponent(query.trim())}`);
    } else {
      navigate('/login');
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-[#F8FAFC] text-[#172033]">
      {/* Sticky Navbar */}
      <header className="bg-white/95 backdrop-blur border-b border-slate-200/80 sticky top-0 z-30">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-5 min-w-0">
            <Link to="/" className="flex items-center gap-2.5 shrink-0">
              <div className="w-9 h-9 rounded-xl bg-[#E53935] text-white flex items-center justify-center shadow-sm">
                <Flame className="w-5 h-5" />
              </div>
              <span className="text-lg font-extrabold tracking-tight text-[#172033]">
                TOMATO <span className="text-[#E53935]">LIVE</span>
              </span>
            </Link>

            <div className="hidden md:flex items-center gap-1.5 text-sm text-[#64748B] relative border-l border-slate-200 pl-4">
              <MapPin className="w-4 h-4 text-[#E53935] shrink-0" />
              <select
                value={selectedArea}
                onChange={(e) => setSelectedArea(e.target.value)}
                aria-label="Select delivery area"
                className="appearance-none bg-transparent pr-5 font-medium text-[#172033] focus:outline-none cursor-pointer"
              >
                {PUNE_AREAS.map((area) => (
                  <option key={area} value={area}>
                    {area}
                  </option>
                ))}
              </select>
              <ChevronDown className="w-3.5 h-3.5 text-[#64748B] pointer-events-none absolute right-0" />
            </div>
          </div>

          <nav className="hidden lg:flex items-center gap-6 text-sm font-medium text-[#64748B]">
            <a href="#categories" className="hover:text-[#172033] transition-colors">
              Categories
            </a>
            <a href="#restaurants" className="hover:text-[#172033] transition-colors">
              Restaurants
            </a>
            <a href="#how-it-works" className="hover:text-[#172033] transition-colors">
              How It Works
            </a>
          </nav>

          <div className="flex items-center gap-2 shrink-0">
            {isAuthenticated && user ? (
              <Link
                to={getHomePathForRole(user.role)}
                className="px-4 py-2 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold transition-colors inline-flex items-center gap-1.5"
              >
                Open Dashboard
                <ArrowRight className="w-4 h-4" />
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  className="px-4 py-2 rounded-xl text-sm font-semibold text-[#172033] hover:bg-slate-100 transition-colors"
                >
                  Login
                </Link>
                <Link
                  to="/register"
                  className="px-4 py-2 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold shadow-sm transition-colors"
                >
                  Sign Up
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      {/* Hero Section */}
      <section className="bg-white border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 lg:py-20 grid grid-cols-1 lg:grid-cols-12 gap-10 items-center">
          <div className="lg:col-span-6 space-y-6">
            <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-red-50 border border-red-100 text-[#B71C1C] text-xs font-semibold">
              <Navigation className="w-3.5 h-3.5" />
              Delivering across {selectedArea}
            </span>
            <h1 className="text-4xl sm:text-5xl font-extrabold tracking-tight text-[#172033] leading-[1.1]">
              Fresh food, <span className="text-[#E53935]">smart dispatch</span> &amp; live order
              tracking.
            </h1>
            <p className="text-base sm:text-lg text-[#64748B] leading-relaxed max-w-xl">
              Order from trusted neighborhood kitchens in Pune and follow every step from kitchen
              preparation to your doorstep with real-time rider updates.
            </p>

            {/* Search Bar */}
            <form
              onSubmit={handleSearch}
              className="flex flex-col sm:flex-row gap-2.5 p-2 rounded-2xl bg-[#F8FAFC] border border-slate-200 shadow-sm max-w-xl"
            >
              <div className="flex items-center gap-2.5 flex-1 px-3 py-2">
                <Search className="w-4 h-4 text-[#64748B] shrink-0" />
                <input
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Search biryani, pizza, dosa, or restaurants..."
                  className="w-full bg-transparent text-sm text-[#172033] placeholder:text-[#64748B] focus:outline-none"
                />
              </div>
              <button
                type="submit"
                className="px-5 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold transition-colors shrink-0 cursor-pointer"
              >
                Explore Food
              </button>
            </form>

            <div className="flex flex-wrap items-center gap-5 text-xs font-medium text-[#64748B] pt-1">
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="w-4 h-4 text-[#16A34A]" /> Verified Order Confirmation
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Truck className="w-4 h-4 text-[#E53935]" /> Nearest-Rider Auto Dispatch
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Bot className="w-4 h-4 text-[#172033]" /> Instant Order Assistant
              </span>
            </div>
          </div>

          <div className="lg:col-span-6 relative">
            <div className="rounded-3xl overflow-hidden border border-slate-200 shadow-xl aspect-[4/3] bg-slate-100">
              <SmartImage
                src={HERO_IMAGE}
                alt="Freshly prepared gourmet Indian and global dishes"
                className="w-full h-full"
              />
            </div>
            <div className="hidden sm:flex items-center gap-3 bg-white border border-slate-200 rounded-2xl shadow-lg px-4 py-3 absolute -bottom-5 left-6">
              <div className="w-10 h-10 rounded-xl bg-emerald-50 text-[#16A34A] flex items-center justify-center">
                <Navigation className="w-5 h-5" />
              </div>
              <div>
                <p className="text-xs font-bold text-[#172033]">Live Delivery Updates</p>
                <p className="text-[11px] text-[#64748B]">Real-time GPS tracking to your door</p>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Popular Food Categories */}
      <section id="categories" className="max-w-7xl mx-auto px-4 sm:px-6 py-14 w-full">
        <div className="flex items-end justify-between mb-6">
          <div>
            <h2 className="text-2xl font-bold text-[#172033]">What are you craving?</h2>
            <p className="text-sm text-[#64748B] mt-0.5">
              Explore popular food categories near you
            </p>
          </div>
          <Link
            to={isAuthenticated && user?.role === 'CUSTOMER' ? '/customer' : '/register'}
            className="text-sm font-semibold text-[#E53935] hover:underline hidden sm:inline-flex items-center gap-1"
          >
            Order now <ArrowRight className="w-4 h-4" />
          </Link>
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-8 gap-4">
          {POPULAR_CATEGORIES.map((cat) => (
            <Link
              key={cat}
              to={isAuthenticated && user?.role === 'CUSTOMER' ? `/customer?cat=${cat}` : '/login'}
              className="group flex flex-col items-center gap-2 p-3 rounded-2xl bg-white border border-slate-200 hover:border-red-200 hover:shadow-md transition-all"
            >
              <div className="w-16 h-16 rounded-full overflow-hidden border-2 border-slate-100 group-hover:border-red-200 transition-colors">
                <SmartImage src={CATEGORY_IMAGES[cat]} alt={cat} className="w-full h-full" />
              </div>
              <span className="text-xs font-semibold text-[#172033]">{cat}</span>
            </Link>
          ))}
        </div>
      </section>

      {/* Featured Restaurants (Live from backend) */}
      <section id="restaurants" className="max-w-7xl mx-auto px-4 sm:px-6 pb-14 w-full">
        <div className="mb-6">
          <h2 className="text-2xl font-bold text-[#172033]">Featured Restaurants</h2>
          <p className="text-sm text-[#64748B] mt-0.5">
            Top neighborhood kitchens serving freshly prepared meals across Pune
          </p>
        </div>

        {loadingCatalog ? (
          <CardSkeleton count={4} />
        ) : restaurants.length === 0 ? (
          <EmptyState
            icon={Store}
            title="Kitchens are loading"
            description="Sign in to browse the latest available restaurants and menus."
          />
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            {restaurants.map((rest) => {
              const categories = [
                ...new Set((rest.menu || []).map((m) => m.category || 'Mains')),
              ]
                .slice(0, 3)
                .join(' • ');
              return (
                <Link
                  key={rest.id}
                  to={isAuthenticated && user?.role === 'CUSTOMER' ? '/customer' : '/login'}
                  className="card card-hover overflow-hidden flex flex-col"
                >
                  <div className="relative h-44 bg-slate-100">
                    <SmartImage
                      src={getRestaurantImage(rest.name, rest.id)}
                      alt={rest.name}
                      className="w-full h-full"
                    />
                    <span className="absolute top-3 left-3 px-2.5 py-1 rounded-full bg-white/95 text-[#172033] text-[11px] font-bold shadow-sm">
                      {rest.menu.length} dishes
                    </span>
                    <span className="absolute bottom-3 right-3 px-2.5 py-1 rounded-lg bg-[#172033]/85 text-white text-[11px] font-semibold inline-flex items-center gap-1">
                      <Clock className="w-3 h-3" /> Freshly Made
                    </span>
                  </div>
                  <div className="p-4 flex-1 flex flex-col justify-between">
                    <div>
                      <h3 className="font-bold text-[#172033] text-base">{rest.name}</h3>
                      <p className="text-xs text-[#64748B] mt-1 truncate">
                        {categories || 'Signature Kitchen'}
                      </p>
                    </div>
                    <div className="mt-3 pt-3 border-t border-slate-100 flex items-center justify-between text-xs text-[#64748B]">
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="w-3.5 h-3.5 text-[#E53935]" /> Pune
                      </span>
                      <span className="font-semibold text-[#E53935]">View Menu →</span>
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        )}
      </section>

      {/* Popular Dishes (Live from backend menus & exact INR prices) */}
      <section className="bg-white border-y border-slate-200 py-14">
        <div className="max-w-7xl mx-auto px-4 sm:px-6">
          <div className="mb-6">
            <h2 className="text-2xl font-bold text-[#172033]">Popular Dishes</h2>
            <p className="text-sm text-[#64748B] mt-0.5">
              Live menu favorites with up-to-date pricing from our partner kitchens
            </p>
          </div>
          {loadingCatalog ? (
            <CardSkeleton count={4} />
          ) : popularDishes.length === 0 ? (
            <EmptyState
              icon={Store}
              title="Menus updating"
              description="Sign in to view all available dishes and place an order."
            />
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
              {popularDishes.map((dish) => (
                <div
                  key={`${dish.restaurantId}-${dish.id ?? dish.name}`}
                  className="card card-hover overflow-hidden flex flex-col"
                >
                  <div className="h-40 bg-slate-100">
                    <SmartImage
                      src={getFoodImage(dish.name, dish.category)}
                      alt={dish.name}
                      className="w-full h-full"
                    />
                  </div>
                  <div className="p-4 flex-1 flex flex-col justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-2">
                        <VegBadge isNonVeg={isNonVegItem(dish.name)} />
                        <span className="text-[11px] font-medium text-[#64748B]">
                          {dish.category || 'Mains'}
                        </span>
                      </div>
                      <h3 className="font-bold text-[#172033] text-sm mt-1.5">{dish.name}</h3>
                      <p className="text-xs text-[#64748B] mt-0.5">{dish.restaurantName}</p>
                    </div>
                    <div className="flex items-center justify-between pt-2 border-t border-slate-100">
                      <span className="font-extrabold text-[#172033]">
                        {formatCurrency(dish.price)}
                      </span>
                      <Link
                        to={isAuthenticated && user?.role === 'CUSTOMER' ? '/customer' : '/login'}
                        className="px-3 py-1.5 rounded-lg bg-red-50 hover:bg-[#E53935] text-[#E53935] hover:text-white text-xs font-bold transition-colors"
                      >
                        Order
                      </Link>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      {/* How It Works */}
      <section id="how-it-works" className="max-w-7xl mx-auto px-4 sm:px-6 py-14 w-full">
        <div className="text-center max-w-2xl mx-auto mb-10">
          <h2 className="text-3xl font-bold text-[#172033]">How Tomato Live Works</h2>
          <p className="text-sm text-[#64748B] mt-2">
            Every order moves smoothly from checkout and kitchen prep to live doorstep delivery.
          </p>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {[
            {
              step: '01',
              icon: Store,
              title: 'Choose & Order Fresh',
              desc: 'Pick dishes from neighborhood kitchens, review your cart total, and confirm your order with reliable duplicate protection.',
            },
            {
              step: '02',
              icon: Timer,
              title: 'Fast Nearest-Rider Dispatch',
              desc: 'As soon as your meal is ready, our dispatch system matches the closest available delivery partner for quick pickup.',
            },
            {
              step: '03',
              icon: Navigation,
              title: 'Live Tracking & Instant Help',
              desc: 'Follow your rider on the way with live status updates and ETA, or ask our order assistant anytime.',
            },
          ].map((s) => {
            const Icon = s.icon;
            return (
              <div key={s.step} className="card p-6 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="w-10 h-10 rounded-xl bg-red-50 text-[#E53935] flex items-center justify-center">
                    <Icon className="w-5 h-5" />
                  </div>
                  <span className="text-xs font-extrabold tracking-widest text-slate-400">
                    STEP {s.step}
                  </span>
                </div>
                <h3 className="font-bold text-[#172033] text-lg">{s.title}</h3>
                <p className="text-sm text-[#64748B] leading-relaxed">{s.desc}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* Why Choose Us + Sample Testimonials */}
      <section id="why-us" className="bg-white border-t border-slate-200 py-14">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 space-y-12">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            {[
              {
                icon: ShieldCheck,
                title: 'Reliable Checkout',
                desc: 'Every order is verified and safeguarded against accidental duplicates.',
              },
              {
                icon: Truck,
                title: 'Smart Rider Matching',
                desc: 'Nearest available delivery partners picked automatically for hot food.',
              },
              {
                icon: Sparkles,
                title: 'Transparent Status',
                desc: 'Clear updates from confirmation and cooking through pickup and drop-off.',
              },
              {
                icon: Bot,
                title: 'Order Assistant',
                desc: 'Real-time answers about your ETA, delivery partner, and order status.',
              },
            ].map((item) => {
              const Icon = item.icon;
              return (
                <div key={item.title} className="p-5 rounded-2xl bg-[#F8FAFC] border border-slate-200">
                  <Icon className="w-5 h-5 text-[#E53935]" />
                  <h3 className="font-bold text-[#172033] text-sm mt-3">{item.title}</h3>
                  <p className="text-xs text-[#64748B] mt-1">{item.desc}</p>
                </div>
              );
            })}
          </div>

          <div>
            <div className="flex flex-wrap items-center justify-between gap-2 mb-5">
              <div>
                <h2 className="text-2xl font-bold text-[#172033]">Customer Highlights</h2>
                <p className="text-xs text-[#64748B] mt-0.5">
                  Illustrative feedback previewing the Tomato Live experience
                </p>
              </div>
              <span className="text-[11px] font-semibold px-2.5 py-1 rounded-full bg-slate-100 text-[#64748B]">
                Sample Testimonials
              </span>
            </div>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
              {SAMPLE_TESTIMONIALS.map((rev) => (
                <div key={rev.name} className="card p-5 space-y-3">
                  <div className="flex gap-0.5 text-amber-400">
                    {Array.from({ length: 5 }).map((_, i) => (
                      <Star key={i} className="w-4 h-4 fill-current" />
                    ))}
                  </div>
                  <p className="text-sm text-[#172033] leading-relaxed">“{rev.text}”</p>
                  <p className="text-xs font-semibold text-[#64748B]">
                    {rev.name} • {rev.area}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      <Footer />
    </div>
  );
};
