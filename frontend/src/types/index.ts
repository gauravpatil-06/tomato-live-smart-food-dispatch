export type UserRole = 'CUSTOMER' | 'RESTAURANT' | 'RIDER' | 'ADMIN';

export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'READY'
  | 'PICKED_UP'
  | 'DELIVERED'
  | 'CANCELLED';

export type PaymentStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED';

export interface GeoPoint {
  lat: number;
  lng: number;
}

export interface UserSummary {
  id: number;
  name: string;
  email: string;
  role: UserRole;
  riderCapacity: number;
  avatarUrl?: string | null;
}

export interface ProfileResponse {
  id: number;
  name: string;
  email: string;
  phone: string | null;
  address: string | null;
  avatarUrl: string | null;
  role: UserRole;
  createdAt: string | null;
  updatedAt: string | null;
  avatarStorageConfigured: boolean;
  riderCapacity?: number | null;
  activeAssignmentsCount?: number | null;
  restaurantLocation?: GeoPoint | null;
  menuItemCount?: number | null;
  totalOrders?: number | null;
}

export interface UpdateProfilePayload {
  name: string;
  phone?: string;
  address?: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: UserSummary;
}

export interface OrderItem {
  name: string;
  quantity: number;
  unitPrice: number;
}

export interface OrderResponse {
  id: number;
  customerId: number;
  customerName?: string | null;
  restaurantId: number;
  restaurantName?: string | null;
  riderId: number | null;
  riderName?: string | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  dispatchStatus?: string | null;
  dispatchReason?: string | null;
  etaMinutes?: number | null;
  items: OrderItem[];
  totalAmount: number;
  restaurantLocation: GeoPoint | null;
  deliveryLocation: GeoPoint | null;
  deliveryAddress: string | null;
  cancelReason: string | null;
  createdAt: string;
  updatedAt: string;
  acceptedAt: string | null;
  readyAt: string | null;
  pickedUpAt: string | null;
  deliveredAt: string | null;
  cancelledAt: string | null;
}

export interface CreateOrderPayload {
  restaurantId: number;
  items: OrderItem[];
  restaurantLocation?: GeoPoint;
  deliveryLocation?: GeoPoint;
  deliveryAddress?: string;
}

export interface MenuItemDto {
  id?: number;
  restaurantId?: number;
  name: string;
  description?: string;
  category?: string;
  price: number;
  available?: boolean;
}

export interface RestaurantDto {
  id: number;
  name: string;
  email?: string;
  location: GeoPoint | null;
  menu: MenuItemDto[];
}

export interface RiderOfferItem {
  offer_id: number;
  order_id: number;
  restaurant_id?: number;
  restaurant_name?: string;
  pickup_location?: GeoPoint;
  delivery_location?: GeoPoint;
  delivery_address?: string;
  distance_km?: number;
  expires_at?: string;
}

export interface RiderOffersResponse {
  offers: RiderOfferItem[];
}

export interface RiderStatusResponse {
  riderId: number;
  online: boolean;
  lat: number | null;
  lng: number | null;
  lastUpdatedAt: string | null;
  capacity: number;
  activeAssignmentsCount: number;
}

export interface LocationResponse {
  riderId: number;
  lat: number;
  lng: number;
  online: boolean;
  updatedAt: string;
}

export interface AcceptOfferResponse {
  assignmentId: number;
  offerId: number;
  orderId: number;
  riderId: number;
  status: string;
  assignedAt: string;
}

export interface TrackingEvent {
  type: string;
  orderId: number;
  riderId: number | null;
  riderName?: string | null;
  offerId?: number | null;
  status: OrderStatus;
  dispatchStatus?: string | null;
  lat: number | null;
  lng: number | null;
  etaMinutes: number | null;
  message?: string | null;
  timestamp: string;
}

export interface SupportAskResponse {
  orderId: number;
  orderStatus: OrderStatus;
  paymentStatus: PaymentStatus;
  riderId: number | null;
  riderLocation: GeoPoint | null;
  etaMinutes: number | null;
  delayReason: string;
  answer: string;
  source: string;
}

export interface AdminRiderActivity {
  riderId: number;
  name: string;
  email?: string;
  accountType?: 'SEEDED' | 'REGISTERED' | 'EVALUATION' | 'VERIFICATION';
  online: boolean;
  activeAssignments: number;
  capacity: number;
  lastUpdatedAt: string | null;
  lat: number | null;
  lng: number | null;
}

export interface AdminPaymentEvent {
  eventId: string;
  eventType: string;
  orderId: number;
  amount: number;
  status: string;
  receivedAt: string;
}

export interface AdminOverviewResponse {
  totalUsers: number;
  totalOrders: number;
  activeOrders: number;
  completedDeliveries: number;
  cancelledOrders: number;
  totalRiders: number;
  availableRiders: number;
  busyRiders: number;
  assignedRiders: number;
  pendingOffersCount: number;
  assignedDeliveries: number;
  unassignedReadyOrders: number;
  failedDispatchAttempts: number;
  statusDistribution: Record<OrderStatus, number>;
  recentOrders: OrderResponse[];
  orderAccountTypes?: Record<string, 'SEEDED' | 'REGISTERED' | 'EVALUATION' | 'VERIFICATION'>;
  accountBreakdown?: Record<'SEEDED' | 'REGISTERED' | 'EVALUATION' | 'VERIFICATION', number>;
  evaluationOrdersCount?: number;
  verificationOrdersCount?: number;
  riderActivity: AdminRiderActivity[];
  paymentEventsCount: number;
  recentPaymentEvents: AdminPaymentEvent[];
  database: string;
  timestamp: string;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
}
