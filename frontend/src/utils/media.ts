export const HERO_IMAGE =
  'https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=1400&q=80';

export const AUTH_IMAGE =
  'https://images.unsplash.com/photo-1565299624946-b28f40a0ae38?auto=format&fit=crop&w=1200&q=80';

export const CATEGORY_IMAGES: Record<string, string> = {
  Biryani: 'https://images.unsplash.com/photo-1563379091339-03b21ab4a4f8?auto=format&fit=crop&w=500&q=75',
  Pizza: 'https://images.unsplash.com/photo-1513104890138-7c749659a591?auto=format&fit=crop&w=500&q=75',
  Burgers: 'https://images.unsplash.com/photo-1568901346375-23c9450c58cd?auto=format&fit=crop&w=500&q=75',
  Dosa: 'https://images.unsplash.com/photo-1668236543090-82eba5ee5976?auto=format&fit=crop&w=500&q=75',
  Mains: 'https://images.unsplash.com/photo-1585937421612-70a008356fbe?auto=format&fit=crop&w=500&q=75',
  Sandwiches: 'https://images.unsplash.com/photo-1528735602780-2552fd46c7af?auto=format&fit=crop&w=500&q=75',
  Beverages: 'https://images.unsplash.com/photo-1461023058943-07fcbe16d735?auto=format&fit=crop&w=500&q=75',
  Desserts: 'https://images.unsplash.com/photo-1551024601-bec78aea704b?auto=format&fit=crop&w=500&q=75',
  Combos: 'https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=500&q=75',
  Rolls: 'https://images.unsplash.com/photo-1626700051175-6818013e1d4f?auto=format&fit=crop&w=500&q=75',
  Sides: 'https://images.unsplash.com/photo-1573140401552-3fab0b24306f?auto=format&fit=crop&w=500&q=75',
  Breakfast: 'https://images.unsplash.com/photo-1589301760014-d929f3979dbc?auto=format&fit=crop&w=500&q=75',
};

const RESTAURANT_BANNERS = [
  'https://images.unsplash.com/photo-1517248135467-4c7edcad34c4?auto=format&fit=crop&w=900&q=75',
  'https://images.unsplash.com/photo-1552566626-52f8b828add9?auto=format&fit=crop&w=900&q=75',
  'https://images.unsplash.com/photo-1555396273-367ea4eb4db5?auto=format&fit=crop&w=900&q=75',
  'https://images.unsplash.com/photo-1414235077428-338989a2e8c0?auto=format&fit=crop&w=900&q=75',
];

export function getRestaurantImage(name: string, id = 0): string {
  const lower = name.toLowerCase();
  if (lower.includes('pizza') || lower.includes('crust')) {
    return CATEGORY_IMAGES.Pizza;
  }
  if (lower.includes('biryani') || lower.includes('deccan')) {
    return CATEGORY_IMAGES.Biryani;
  }
  if (lower.includes('udupi') || lower.includes('dosa') || lower.includes('sagar')) {
    return CATEGORY_IMAGES.Dosa;
  }
  if (lower.includes('spice') || lower.includes('villa')) {
    return CATEGORY_IMAGES.Mains;
  }
  return RESTAURANT_BANNERS[Math.abs(id) % RESTAURANT_BANNERS.length];
}

export function getFoodImage(name: string, category?: string): string {
  const lower = name.toLowerCase();
  if (lower.includes('pizza')) return CATEGORY_IMAGES.Pizza;
  if (lower.includes('biryani')) return CATEGORY_IMAGES.Biryani;
  if (lower.includes('burger')) return CATEGORY_IMAGES.Burgers;
  if (lower.includes('dosa')) return CATEGORY_IMAGES.Dosa;
  if (lower.includes('sandwich')) return CATEGORY_IMAGES.Sandwiches;
  if (lower.includes('roll') || lower.includes('kebab')) return CATEGORY_IMAGES.Rolls;
  if (lower.includes('coffee') || lower.includes('chai') || lower.includes('lassi') || lower.includes('shake')) {
    return CATEGORY_IMAGES.Beverages;
  }
  if (lower.includes('cake') || lower.includes('jamun') || lower.includes('tukda') || lower.includes('dessert')) {
    return CATEGORY_IMAGES.Desserts;
  }
  if (lower.includes('idli') || lower.includes('vada')) return CATEGORY_IMAGES.Breakfast;
  if (lower.includes('garlic bread')) return CATEGORY_IMAGES.Sides;
  if (category && CATEGORY_IMAGES[category]) return CATEGORY_IMAGES[category];
  return CATEGORY_IMAGES.Mains;
}

export function isNonVegItem(name: string): boolean {
  const lower = name.toLowerCase();
  return ['chicken', 'mutton', 'fish', 'prawn', 'egg', 'bbq chicken', 'seekh', 'keema', 'beef', 'pork']
    .some((kw) => lower.includes(kw));
}

export const POPULAR_CATEGORIES = [
  'Biryani',
  'Pizza',
  'Burgers',
  'Dosa',
  'Mains',
  'Sandwiches',
  'Beverages',
  'Desserts',
];

export const PUNE_AREAS = [
  'Koregaon Park, Pune',
  'FC Road, Pune',
  'Baner, Pune',
  'Aundh, Pune',
  'Shivajinagar, Pune',
  'Viman Nagar, Pune',
];
