# Tomato Live – MongoDB Database Design

Database name: `tomato_live` (configurable via `MONGODB_DATABASE`).

All IDs for domain collections (`users`, `orders`, `rider_offers`, `rider_assignments`, `payments`) are monotonically increasing `Long` values generated atomically from the `counters` collection.

---

## Collections & Indexes

### 1. `counters`
| Field | Type | Notes |
|---|---|---|
| `_id` | String | Sequence name (e.g., `users`, `orders`) |
| `seq` | Long | Atomically incremented via `$inc` |

### 2. `users`
| Field | Type | Notes |
|---|---|---|
| `_id` | Long | Primary key |
| `name` | String | Display name |
| `email` | String | **Unique index**, stored lowercase |
| `passwordHash` | String | BCrypt hash (never returned in API) |
| `role` | Enum (`UserRole`) | `CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN` (indexed) |
| `riderCapacity` | Int | Max concurrent active deliveries for riders |
| `activeAssignmentsCount` | Int | Atomically incremented/decremented with capacity guard |
| `defaultLocation` | GeoJsonPoint | Optional restaurant origin coordinates |
| `createdAt` | Instant | Creation timestamp |

### 3. `orders` (with embedded `order_items`)
| Field | Type | Notes |
|---|---|---|
| `_id` | Long | Primary key |
| `customerId` | Long | Indexed ref to `users._id` |
| `restaurantId` | Long | Indexed ref to `users._id` |
| `riderId` | Long | Nullable indexed ref to assigned `users._id` |
| `status` | Enum (`OrderStatus`) | Indexed |
| `paymentStatus` | Enum (`PaymentStatus`) | `PENDING`, `SUCCEEDED`, `FAILED` |
| `items` | Array\<OrderItem\> | Embedded `{ name, quantity, unitPrice (Decimal128) }` |
| `totalAmount` | Decimal128 | Exact monetary precision |
| `restaurantLocation` | GeoJsonPoint | `[lng, lat]` |
| `deliveryLocation` | GeoJsonPoint | `[lng, lat]` |
| `deliveryAddress` | String | Optional text address |
| `idempotencyKey` | String | Client key reference |
| `cancelReason` | String | Optional cancellation reason |
| `createdAt`, `updatedAt`, `acceptedAt`, `readyAt`, `pickedUpAt`, `deliveredAt`, `cancelledAt` | Instant | Lifecycle audit timestamps |

### 4. `rider_locations`
Stores **only the latest location per rider** (no unbounded history growth).

| Field | Type | Notes |
|---|---|---|
| `_id` (`riderId`) | Long | One document per rider |
| `location` | GeoJsonPoint | **`2dsphere` geospatial index** (`[lng, lat]`) |
| `lat`, `lng` | Double | Convenience scalar fields |
| `online` | Boolean | Online flag |
| `updatedAt` | Instant | Indexed; riders older than 60s are treated as offline |

### 5. `rider_offers`
| Field | Type | Notes |
|---|---|---|
| `_id` | Long | Primary key |
| `orderId` | Long | Indexed |
| `riderId` | Long | Indexed |
| `status` | Enum (`OfferStatus`) | `PENDING`, `ACCEPTED`, `REJECTED`, `EXPIRED`, `CANCELLED` |
| `distanceKm` | Double | Computed distance at offer time |
| `createdAt`, `expiresAt`, `respondedAt` | Instant | 30s expiry window |

Indexes:
- Compound unique: `{ orderId: 1, riderId: 1 }`
- Compound query: `{ riderId: 1, status: 1, expiresAt: 1 }`

### 6. `rider_assignments`
| Field | Type | Notes |
|---|---|---|
| `_id` | Long | Primary key |
| `orderId` | Long | Indexed |
| `riderId` | Long | Indexed |
| `offerId` | Long | Originating offer |
| `active` | Boolean | `true` while delivery is active |
| `status` | String | `ACTIVE`, `COMPLETED`, `CANCELLED` |
| `assignedAt`, `completedAt` | Instant | Timestamps |

Critical index (created in `MongoConfig`):
- **Partial Unique Index** `idx_unique_active_order_assignment`: `{ orderId: 1 }` where `{ active: true }`  
  Guarantees at the database level that no order can ever have two active rider assignments.

### 7. `payments`
| Field | Type | Notes |
|---|---|---|
| `_id` | Long | Primary key |
| `orderId` | Long | **Unique index** (at most one payment record per order) |
| `amount` | Decimal128 | Exact monetary value |
| `status` | Enum (`PaymentStatus`) | `SUCCEEDED` |
| `eventId` | String | Webhook event ID |
| `paidAt`, `createdAt` | Instant | Timestamps |

### 8. `payment_webhook_events`
| Field | Type | Notes |
|---|---|---|
| `_id` (`eventId`) | String | Inherently unique; rejects duplicate events |
| `eventType` | String | e.g., `payment.succeeded` |
| `orderId` | Long | Indexed |
| `amount` | Decimal128 | Amount from webhook |
| `status` | String | `RECEIVED`, `PROCESSED`, `FAILED_AMOUNT_MISMATCH`, `IGNORED` |
| `signatureTimestamp` | Long | Unix seconds from `X-Signature` |
| `receivedAt` | Instant | Timestamp |

### 9. `idempotency_records`
| Field | Type | Notes |
|---|---|---|
| `_id` | String | MongoDB ObjectId |
| `userId` | Long | Customer user ID |
| `idempotencyKey` | String | Value from `Idempotency-Key` header |
| `orderId` | Long | Created order ID |
| `createdAt` | Instant | Timestamp |

Index:
- **Compound Unique Index**: `{ userId: 1, idempotencyKey: 1 }`

### 10. `dispatch_jobs`
Durable state machine for async rider dispatch and timeout handling.

| Field | Type | Notes |
|---|---|---|
| `_id` | String | MongoDB ObjectId |
| `orderId` | Long | **Unique index** |
| `status` | String | `PENDING`, `WAITING_OFFER`, `ASSIGNED`, `EXHAUSTED`, `CANCELLED` |
| `attemptedRiderIds` | Array\<Long\> | Riders already offered this order |
| `currentOfferId` | Long | Latest offer ID |
| `currentOfferExpiresAt` | Instant | Latest offer expiry |
| `lockedBy`, `lockedUntil` | String / Instant | Atomic lease lock for multi-worker safety |
| `nextRunAt` | Instant | Indexed with `status` for poller |
| `attempts` | Int | Empty-retry counter |
| `createdAt`, `updatedAt` | Instant | Timestamps |
