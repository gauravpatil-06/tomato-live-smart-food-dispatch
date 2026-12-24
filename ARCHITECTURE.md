# Tomato Live – System Architecture

TOMATO LIVE is a full-stack food order dispatch and real-time tracking system built with React (Vite + TypeScript), Spring Boot 3.4.5 (Java 21), and MongoDB Atlas (`tomato_live`).

This document describes the architecture as implemented in the repository and deployed on Vercel (frontend), Render (backend), and MongoDB Atlas (database).

## 1. High-Level System Architecture

```mermaid
flowchart LR
    subgraph ClientLayer["Client Layer"]
        FE["React Frontend (Vite + TypeScript)"]
        Eval["Automated Eval Harness"]
        MockPay["External or Mock Webhook Caller"]
    end

    subgraph BackendLayer["Spring Boot Backend (Java 21)"]
        Sec["Spring Security + JwtAuthenticationFilter"]
        Ctrl["REST Controllers"]
        WH["PaymentWebhookController"]
        Auth["AuthService"]
        Order["OrderService + OrderStateMachine"]
        Loc["RiderLocationService"]
        Dispatch["DispatchService"]
        PaySvc["PaymentWebhookService"]
        Track["TrackingService (SSE)"]
        Support["SupportService"]
        Poll["@Scheduled Poller + ThreadPoolTaskExecutors"]
    end

    subgraph DataLayer["Data and External Services"]
        Mongo["MongoDB Atlas (tomato_live)"]
        Groq["Groq Chat Completions API (Optional)"]
    end

    FE -->|"REST + Bearer JWT"| Sec
    Eval -->|"REST + Bearer JWT"| Sec
    Sec --> Ctrl
    MockPay -->|"POST /api/payments/webhook + X-Signature"| WH

    Ctrl --> Auth
    Ctrl --> Order
    Ctrl --> Loc
    Ctrl --> Dispatch
    Ctrl --> Support
    Ctrl --> Track
    WH --> PaySvc

    Order -->|"Status = READY"| Dispatch
    Poll --> Dispatch
    Dispatch -->|"2dsphere geoNear + Haversine sort"| Mongo
    Auth --> Mongo
    Order --> Mongo
    Loc --> Mongo
    PaySvc --> Mongo
    Support --> Mongo
    Support -.->|"HTTPS when GROQ_API_KEY is set"| Groq

    Order -->|"Status events"| Track
    Loc -->|"GPS location events"| Track
    Dispatch -->|"Offer and assignment events"| Track
    PaySvc -->|"Payment confirmation event"| Track
    Track -.->|"SSE stream (SseEmitter)"| FE
```

### Primary Backend Modules

| Module | Class / File | Responsibility |
|---|---|---|
| Security | `SecurityConfig`, `JwtAuthenticationFilter`, `JwtService` | Stateless JWT authentication, BCrypt password hashing, role-based authorization (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`), CORS configuration, and async/error dispatcher handling for SSE |
| Authentication | `AuthController`, `AuthService` | User registration (`POST /api/auth/signup`, blocking public `ADMIN`), login (`POST /api/auth/login`), and live profile sync (`GET /api/auth/me`) |
| Profile and Avatars | `ProfileController`, `ProfileService`, `AvatarImageProcessor`, `AvatarStorageService` | Authenticated profile retrieval/edit (`GET`/`PUT /api/profile`), magic-byte image validation, metadata stripping, `512×512` resize and compression, and MongoDB GridFS storage (`POST`/`GET`/`DELETE /api/profile/avatar`) |
| Restaurants and Menus | `RestaurantController` | Authenticated listing (`GET /api/restaurants`), public branded catalog without emails (`GET /api/restaurants/public`), menu management, and pickup coordinates (`POST /api/restaurants/{id}/location`) |
| Orders | `OrderController`, `OrderService`, `OrderStateMachine` | Idempotent order creation, ownership checks, strict lifecycle transitions, payment gating, and server-signed mock payment trigger (`POST /api/orders/{id}/pay`) |
| Rider Location | `RiderController`, `RiderLocationService`, `GeoUtils` | Location pings (`POST /api/riders/{id}/location`), availability toggle (`POST /api/riders/{id}/offline`), 60-second staleness check, `2dsphere` nearby rider queries, and Haversine ETA calculation |
| Smart Dispatch | `DispatchService` | MongoDB-backed asynchronous job leasing, nearest-rider offer creation, 30-second expiry, immediate reject rotation, atomic acceptance, capacity enforcement, and retry handling |
| Live Tracking | `TrackingService` | In-memory `SseEmitter` registries per order and per rider, initial state snapshots, and asynchronous event fan-out |
| Payments | `PaymentWebhookController`, `PaymentWebhookService` | HMAC-SHA256 raw-body verification, replay window validation, webhook event idempotency, amount verification, and MongoDB transaction support |
| AI Support | `SupportController`, `SupportService` | Delay reason classification, optional Groq API integration, and database-grounded fallback responses |
| Admin and Health | `AdminController`, `HealthController` | Platform KPIs, account-type classification (`SEEDED`, `REGISTERED`, `EVALUATION`, `VERIFICATION`), order/rider/webhook visibility, and live MongoDB ping health check |
| Evaluation Hook | `EvalController`, `EvalService` | Test actor generation (`POST /api/eval/actors`) gated by `EVAL_MODE` |

### Concurrency and Async Executors

Configured in `AsyncConfig`:

- `dispatchExecutor`: `corePoolSize = 4`, `maxPoolSize = 12`, `queueCapacity = 200`, prefix `dispatch-`.
- `trackingExecutor`: `corePoolSize = 2`, `maxPoolSize = 8`, `queueCapacity = 500`, prefix `tracking-`.
- Scheduled dispatch poller runs via `@Scheduled(fixedDelayString = "${app.dispatch.poll-interval-ms:2000}")` (default 2 seconds).

## 2. Frontend Architecture

The frontend is a single-page application built with React 18, Vite 6, TypeScript, Tailwind CSS v4, React Router v7, Axios, Recharts, Lucide React, and Sonner.

```mermaid
flowchart LR
    subgraph Frontend["React Frontend (Vite + TypeScript)"]
        LP["LandingPage (Public Catalog)"]
        AuthUI["LoginPage and RegisterPage"]
        Cust["CustomerDashboard"]
        Rest["RestaurantDashboard"]
        Rider["RiderDashboard"]
        Admin["AdminDashboard"]
        Ctx["AuthContext (JWT + /api/auth/me)"]
        Svc["Axios Services (api.ts)"]
        SSE["EventSource Client (trackingService.ts)"]
    end

    subgraph Backend["Spring Boot REST API"]
        RestAPI["REST Endpoints (/api/**)"]
        StreamAPI["SSE Endpoints (/track and /events)"]
    end

    DB["MongoDB Atlas (tomato_live)"]

    LP -->|"GET /api/restaurants/public"| RestAPI
    AuthUI --> Ctx
    Ctx --> Svc
    Cust --> Svc
    Rest --> Svc
    Rider --> Svc
    Admin --> Svc
    Svc -->|"HTTP + Bearer JWT"| RestAPI
    RestAPI --> DB

    Cust --> SSE
    Rider --> SSE
    SSE -.->|"SSE: order and rider streams"| StreamAPI
```

### Frontend Views and Responsibilities

| View / Module | Route | Role | Key Responsibilities |
|---|---|---|---|
| `LandingPage` | `/` | Public | Area selector, search entry, live restaurants and dishes loaded from `GET /api/restaurants/public` (no owner emails exposed, empty evaluation restaurants hidden), how-it-works overview, and clearly labeled sample testimonials |
| `LoginPage` / `RegisterPage` | `/login`, `/register` | Public | Email/password sign-in, role helper tabs (`?role=`), password visibility toggle, and public signup restricted to `CUSTOMER`, `RESTAURANT`, and `RIDER` |
| `CustomerDashboard` | `/customer` | `CUSTOMER` | Restaurant discovery from `GET /api/restaurants/public`, search and category filters, Veg/Non-Veg indicators, cart and checkout, simulated payment button, order history, live SSE tracking panel, and AI order support chat |
| `RestaurantDashboard` | `/restaurant` | `RESTAURANT` | Order queue with payment status separation, Accept/Reject/Mark READY actions, dispatch retry and pickup coordinate setup, category-dropdown Add Menu Item form, category-grouped Published Menu, and status analytics chart |
| `RiderDashboard` | `/rider` | `RIDER` | Mobile-friendly online/offline toggle with GPS polling every 5 seconds, race-guarded browser geolocation callbacks, real-time pending offers with 30-second countdown, Accept/Reject actions, delivery capacity bar, and Pickup/Delivered controls |
| `AdminDashboard` | `/admin` | `ADMIN` | Full visibility over all Atlas records, exact totals, account breakdown (`SEEDED`, `REGISTERED`, `EVALUATION`, `VERIFICATION`), order monitor with customer names, rider fleet with emails and types, payment event log, status charts, and health status |
| `AuthContext` | Shared | All | Persists JWT and user summary in `localStorage`, synchronizes updates from `GET /api/auth/me` on load, and updates sidebar name/avatar immediately after profile edits |
| `ProfilePage` and `useAuthenticatedAvatarUrl` | Dashboard tab | All roles | Shared profile view/edit UI and avatar upload/preview/replace/remove controls; fetches `GET /api/profile/avatar` via Axios Blob with `Bearer` JWT so raw GridFS IDs are never exposed; falls back to initials when no avatar exists |
| `trackingService.ts` | Shared | `CUSTOMER`, `RIDER`, `RESTAURANT`, `ADMIN` | Uses native `EventSource` with token query parameter support to subscribe to order tracking and rider offer streams |

## 3. Order Lifecycle State Machine

Payment status (`paymentStatus`: `PENDING`, `SUCCEEDED`, `FAILED`) and order status (`status`) are intentionally tracked as separate fields.

- A valid `payment.succeeded` webhook updates `paymentStatus` to `SUCCEEDED`, while the order remains in `PLACED`.
- A valid `payment.failed` webhook updates `paymentStatus` to `FAILED` and keeps restaurant acceptance blocked.
- Moving `PLACED` to `ACCEPTED` is an explicit restaurant (or admin) operation and fails with HTTP `422` unless `paymentStatus == SUCCEEDED`.
- Moving `ACCEPTED` to `READY` also requires `paymentStatus == SUCCEEDED` and asynchronously enqueues rider dispatch.
- Cancellation is permitted only before `PICKED_UP` (`PLACED`, `ACCEPTED`, `READY`).

```mermaid
stateDiagram-v2
    [*] --> PLACED: Customer POST /api/orders (paymentStatus = PENDING)
    PLACED --> PLACED: payment.succeeded webhook (paymentStatus = SUCCEEDED)
    PLACED --> PLACED: payment.failed webhook (paymentStatus = FAILED)
    PLACED --> ACCEPTED: Restaurant accepts (requires paymentStatus = SUCCEEDED)
    ACCEPTED --> READY: Restaurant marks READY (requires paymentStatus = SUCCEEDED, enqueues dispatch)
    READY --> PICKED_UP: Assigned rider picks up order (requires assigned rider)
    PICKED_UP --> DELIVERED: Assigned rider delivers order (releases rider capacity)
    PLACED --> CANCELLED: Customer / Restaurant / Admin
    ACCEPTED --> CANCELLED: Customer / Restaurant / Admin
    READY --> CANCELLED: Customer / Restaurant / Admin (cancels dispatch)
    DELIVERED --> [*]
    CANCELLED --> [*]
```

## 4. Smart Rider Dispatch Workflow

When an order transitions to `READY`, `OrderService` calls `DispatchService.enqueueDispatch(orderId)`, which upserts a `dispatch_jobs` document and triggers asynchronous execution on `dispatchExecutor`.

```mermaid
flowchart TD
    A["Order moves to READY"] --> B["Upsert DispatchJob (status = PENDING)"]
    B --> C["Schedule @Async worker on dispatchExecutor"]
    C --> D["Atomically lease job (lockedBy + lockedUntil = now + 15s)"]
    D --> E{"Order still READY and unassigned?"}
    E -->|"No"| Z["Mark job CANCELLED or ASSIGNED"]
    E -->|"Yes"| F{"Current offer pending?"}
    F -->|"Yes, not expired"| G["Release lock; nextRunAt = expiresAt"]
    F -->|"Yes, expired"| H["Atomically mark offer EXPIRED + publish SSE"]
    F -->|"No"| I["Resolve origin (order restaurantLocation -> user defaultLocation -> deliveryLocation)"]
    H --> I
    I --> J{"Valid origin coordinates?"}
    J -->|"No"| K["Mark EXHAUSTED (MISSING_RESTAURANT_COORDINATES)"]
    J -->|"Yes"| L["MongoDB 2dsphere geoNear: online=true, updatedAt >= now-60s, radius=10km"]
    L --> M["Exclude attemptedRiderIds; sort nearest-first via Haversine"]
    M --> N{"Candidate below riderCapacity?"}
    N -->|"Yes"| O["Insert RiderOffer (expiresAt = now + 30s)"]
    O --> P["Update DispatchJob to WAITING_OFFER + publish SSE"]
    N -->|"No"| Q{"attempts + 1 >= 12?"}
    Q -->|"No"| R["Release lock; retry in 5s"]
    Q -->|"Yes"| S["Mark EXHAUSTED (NO_ELIGIBLE_RIDERS) + publish DISPATCH_FAILED"]
```

### Dispatch Rules Verified in Code

- **Geospatial search**: MongoDB `2dsphere` index on `rider_locations.location` (`GeoJsonPoint(lng, lat)`), default search radius `10.0 km` (`DISPATCH_RADIUS_KM`).
- **Nearest-first selection**: After `geoNear`, candidates are explicitly sorted by exact Haversine distance (`GeoUtils.haversineKm`).
- **Online freshness limit**: Riders without a ping within `60` seconds (`RIDER_OFFLINE_SECONDS`) or with `online = false` are excluded.
- **Capacity check**: Only riders where `activeAssignmentsCount < riderCapacity` receive offers, and capacity is reserved atomically on accept.
- **Offer expiry and rotation**: Offers expire after `30` seconds (`DISPATCH_OFFER_TIMEOUT_SECONDS`). Explicit rejection (`POST /api/riders/{id}/offers/{offerId}/reject`) immediately resets the job to `PENDING` and triggers the next eligible rider search.
- **Exhaustion and retry**: After `12` empty search attempts (`RETRY_DELAY_SECONDS = 5`), the job is marked `EXHAUSTED` with `failureReason` (`NO_ELIGIBLE_RIDERS` or `MISSING_RESTAURANT_COORDINATES`). Manual/recovery retry is exposed via `POST /api/orders/{id}/dispatch/retry` (and automatically invoked when a restaurant saves pickup coordinates).
- **Capacity release**: Completing a delivery (`DELIVERED`) or cancelling an assigned order marks the active `rider_assignments` document inactive and decrements `activeAssignmentsCount`.

## 5. Concurrency Safety Strategy

| Risk | Protection Mechanism |
|---|---|
| Duplicate order creation | Compound unique index on `idempotency_records(userId, idempotencyKey)` reserved via `insert` before saving the order; duplicate requests return the existing order (`HTTP 200`) |
| Duplicate webhook delivery | `payment_webhook_events._id = eventId` unique insert plus unique `payments.orderId` index |
| Two workers dispatching the same order | Atomic `findAndModify` lease lock on `dispatch_jobs` using `lockedBy` and `lockedUntil` (`15s` default) |
| Late acceptance after 30s expiry | Conditional atomic update on `rider_offers` requiring `status == PENDING` and `expiresAt > now` |
| Duplicate offer acceptance | Conditional atomic transition `PENDING -> ACCEPTED` succeeds exactly once |
| Two riders accepting the same order | Partial unique index `idx_unique_active_order_assignment` on `rider_assignments(orderId)` where `active == true` (ensured on startup in `MongoConfig`) |
| Rider capacity overflow | Atomic `findAndModify` filter with `$expr: { $lt: ["$activeAssignmentsCount", "$riderCapacity"] }` before incrementing `activeAssignmentsCount` |
| Stale order status transition | Conditional `findAndModify` matching the expected current `status` |
| Non-transactional fallback | When `MONGODB_TRANSACTIONS_ENABLED=false`, `DispatchService.acceptOffer` runs atomic steps with compensating rollback (`executeAcceptanceWithCompensation`) |

## 6. Payment Flow and Webhook Verification

### Simulated Payment vs. Webhook Verification

No real payment gateway (such as Razorpay or Stripe) is currently integrated. The system separates the simulated trigger from the verified webhook handler:

1. **Simulated payment trigger (`POST /api/orders/{id}/pay`)**: Allows the authenticated customer (or admin) to simulate checkout payment for a `PLACED` order. The backend constructs a `payment.succeeded` payload, signs it using `PAYMENT_WEBHOOK_SECRET`, and passes it directly into `PaymentWebhookService.processWebhook`.
2. **Webhook verification endpoint (`POST /api/payments/webhook`)**: Verifies any incoming payment event payload using HMAC-SHA256 before updating MongoDB.

### Verification Steps in `PaymentWebhookService`

1. Read exact raw request bytes (`@RequestBody byte[]`).
2. Require and parse `X-Signature: t=<unix_seconds>,v1=<hex_signature>`.
3. Enforce timestamp freshness within `±PAYMENT_WEBHOOK_TOLERANCE_SECONDS` (default `300` seconds) to reject replayed requests.
4. Compute `HMAC-SHA256(PAYMENT_WEBHOOK_SECRET, "<t>.<raw body>")` as lowercase hexadecimal.
5. Compare signatures in constant time using `MessageDigest.isEqual`.
6. Execute processing inside a `TransactionTemplate` (MongoDB replica-set transaction) when `MONGODB_TRANSACTIONS_ENABLED=true`.
7. Atomically insert `eventId` into `payment_webhook_events` to reject duplicate deliveries (`HTTP 409`).
8. Handle event types:
   - `payment.failed`: Sets `order.paymentStatus = FAILED` (while `status == PLACED` and `paymentStatus != SUCCEEDED`).
   - `payment.succeeded`: Validates `amount.compareTo(order.totalAmount) == 0`, rejects cancelled orders, inserts `Payment(SUCCEEDED)` (unique `orderId`), and updates `order.paymentStatus = SUCCEEDED` **without** changing `order.status` from `PLACED`.
   - Other event types: Recorded as `IGNORED`.
9. Publish `ORDER_STATUS_UPDATE` via SSE only after persistence succeeds.

## 7. Live Tracking Architecture

Real-time updates use Server-Sent Events (`SseEmitter`) with a 30-minute timeout (`SSE_TIMEOUT_MS = 30 * 60 * 1000L`):

- **Order tracking stream**: `GET /api/orders/{id}/track` (authorized for owning customer, owning restaurant, assigned rider, or admin).
- **Rider offer stream**: `GET /api/riders/{id}/events` (authorized for owning rider or admin).
- **Reconnection snapshot**: Subscribing to an order stream immediately emits a `SNAPSHOT` event with the current order status, assigned rider name/ID, latest GPS coordinates, and ETA. Subscribing to a rider stream emits `CONNECTED`.
- **Event types emitted**:
  - Order stream: `SNAPSHOT`, `ORDER_STATUS_UPDATE`, `RIDER_OFFER_CREATED`, `RIDER_OFFER_EXPIRED`, `RIDER_ASSIGNED`, `RIDER_LOCATION_UPDATE`, `DELIVERY_PICKED_UP`, `DELIVERY_COMPLETED`, `DISPATCH_FAILED`.
  - Rider stream: `CONNECTED`, `RIDER_OFFER_CREATED`, `RIDER_OFFER_EXPIRED`.
- **Location fan-out**: Every `POST /api/riders/{id}/location` upserts the rider's latest coordinates and asynchronously broadcasts `RIDER_LOCATION_UPDATE` on `trackingExecutor` to active `READY` and `PICKED_UP` orders assigned to that rider.
- **ETA calculation**: `GeoUtils.estimateEtaMinutes` uses great-circle Haversine distance divided by `RIDER_AVG_SPEED_KMH` (default `25.0 km/h`), rounded up to whole minutes (`0` when `DELIVERED`, `null` when `CANCELLED` or coordinates are unavailable). When `PICKED_UP`, ETA uses rider-to-customer distance; earlier, it sums rider-to-restaurant plus restaurant-to-customer distance when both are available. This is a simplified straight-line model and does not account for road detours or live traffic.
- **Spring Security compatibility**: `SecurityConfig` permits `DispatcherType.ASYNC` and `DispatcherType.ERROR` so async SSE flushes are not blocked after initial JWT validation.

## 8. AI Support and Delay Classification

`POST /api/support/ask` reads the actual order, payment status, active rider assignment, latest rider location, and Haversine ETA from MongoDB before answering.

- **Delay classification (`SupportService.classifyDelayReason`)**:
  - `NO_DELAY`
  - `PAYMENT_DELAY` (`PLACED`, unpaid for 5+ minutes)
  - `RESTAURANT_PREPARATION_DELAY` (`ACCEPTED` for 20+ minutes)
  - `RIDER_ASSIGNMENT_DELAY` (`READY`, unassigned for 5+ minutes)
  - `RIDER_TRAVEL_DELAY` (`PICKED_UP`, ETA > 25 min or travel >= 30 min)
  - `UNKNOWN_REASON`
- **LLM integration**: Calls the configured Groq Chat Completions API (`GROQ_API_KEY`, `GROQ_MODEL`, default `llama-3.3-70b-versatile`) with a 10-second timeout (`GROQ_TIMEOUT_MS`).
- **Safe fallback**: If `GROQ_API_KEY` is blank or the Groq call fails, returns a deterministic summary strictly derived from MongoDB records with `source = "DATABASE_FALLBACK"`.

## 9. Profile Management and MongoDB GridFS Storage

Profile management is implemented across all four roles (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`) without external image-hosting dependencies.

### Endpoints

| Method | Endpoint | Auth | Behavior |
|---|---|---|---|
| `GET` | `/api/profile` | JWT | Returns safe `ProfileResponse` (excludes `passwordHash` and `avatarGridFsId`) with role-specific read-only counts |
| `PUT` | `/api/profile` | JWT | Targeted MongoDB update strictly for `name`, `phone`, `address`, and `updatedAt` on `actor.getId()`; `email`, `role`, `id`, and capacity remain immutable |
| `POST` | `/api/profile/avatar` | JWT | Validates, resizes, compresses, strips metadata, stores in GridFS, updates user reference, and deletes the previous GridFS file |
| `GET` | `/api/profile/avatar` | JWT | Streams the authenticated user's image bytes with `Content-Type`, `Cache-Control: private, max-age=3600`, and `X-Content-Type-Options: nosniff` |
| `DELETE` | `/api/profile/avatar` | JWT | Atomically unsets avatar references on the user doc and removes the GridFS file (safe on repeated calls or missing files) |

### Validation, Compression, and Storage Flow

```mermaid
flowchart LR
    UI["ProfilePage (React)"] -->|"POST /api/profile/avatar (Multipart + JWT)"| Ctrl["ProfileController"]
    Ctrl --> Svc["ProfileService"]
    Svc --> Proc["AvatarImageProcessor"]
    Proc -->|"MIME + magic bytes + <=2 MB + <=25M px"| Resize["Resize <=512x512 + Fresh BufferedImage"]
    Resize -->|"Opaque -> JPEG 0.82 / Alpha -> PNG"| Grid["AvatarStorageService (GridFsTemplate)"]
    Grid --> Atlas["MongoDB GridFS: avatars.files + avatars.chunks"]
    Svc -->|"Set avatarGridFsId + avatarUrl"| Users["users Collection"]
```

- **Pure-Java WebP support:** Uses `com.twelvemonkeys.imageio:imageio-webp:3.15.3` so JPEG, PNG, and WebP decode cleanly across Windows and Linux Docker environments without native binaries.
- **Metadata removal:** Rendering the decoded pixels into a fresh `BufferedImage` strips EXIF, GPS, and comment metadata.
- **Failure safety:** The new GridFS file is stored before updating `users`; if the user update fails, the new GridFS file is deleted and the previous avatar stays intact. Old GridFS files are deleted only after the user reference update succeeds.
- **Ownership and IDOR protection:** Every endpoint derives identity strictly from `@AuthenticationPrincipal AuthenticatedUser` (verified JWT); frontend-supplied user IDs are never accepted.
- **Self-healing missing files:** If a user's `avatarGridFsId` points to a missing GridFS document, `GET /api/profile/avatar` clears the dangling reference and returns HTTP `404`.

## 10. Data Model and Key Indexes

Database: `tomato_live` (MongoDB Atlas).

| Collection | Purpose | Key Indexes and Constraints |
|---|---|---|
| `users` | Customers, restaurants, riders, and admin accounts | Unique `email`; index on `role`; `defaultLocation` GeoJSON point; optional `phone`, `address`, `avatarUrl`, internal `avatarGridFsId`, `updatedAt`; `riderCapacity` and `activeAssignmentsCount` |
| `menu_items` | Restaurant menu items and INR prices | Linked via `restaurantId` |
| `orders` | Order lifecycle, items, totals, coordinates, and timestamps | References `customerId`, `restaurantId`, `riderId`; separate `status` and `paymentStatus` fields; `Decimal128` monetary precision |
| `idempotency_records` | Order creation deduplication | Compound unique index on `(userId, idempotencyKey)` |
| `rider_locations` | Latest rider GPS coordinates and online flag | `_id = riderId`; `2dsphere` index on `location` (`GeoJsonPoint`) |
| `dispatch_jobs` | Durable async dispatch state and lease locks | Unique/lookup by `orderId`; `status`, `nextRunAt`, `lockedBy`, `lockedUntil`, `attemptedRiderIds`, `failureReason` |
| `rider_offers` | Dispatch offers sent to riders with expiry | Lookup by `(riderId, status, expiresAt)` |
| `rider_assignments` | Active and historical order-to-rider assignments | Partial unique index `idx_unique_active_order_assignment` on `(orderId)` where `active = true` |
| `payments` | Confirmed payment records | Unique `orderId` |
| `payment_webhook_events` | Audit trail and deduplication for webhooks | `_id = eventId` (unique) |
| `counters` | Atomic monotonic sequence IDs (`Long`) | `_id = collectionName`, `$inc: { seq: 1 }` |
| `avatars.files` / `avatars.chunks` | MongoDB GridFS compressed profile pictures and metadata (`userId`, `contentType`, `originalFilename`, `uploadedAt`, dimensions, byte sizes) | Default GridFS indexes on `files.filename`/`uploadDate` and `chunks(files_id, n)` |

## 11. Deployment Architecture

TOMATO LIVE is deployed using Vercel (frontend), Render (backend via root `Dockerfile`), and MongoDB Atlas (`tomato_live`).

```mermaid
flowchart LR
    User["End User Browser"] -->|"HTTPS"| Vercel["Frontend: Vercel (Deployed)"]
    Vercel -->|"REST + Bearer JWT"| Render["Backend: Render (Docker, Deployed)"]
    Vercel -.->|"SSE Tracking"| Render
    Render -->|"TLS + MONGODB_URI"| Atlas["MongoDB Atlas: tomato_live + GridFS"]
    Render -.->|"Optional HTTPS"| Groq["Groq API (Optional)"]
```

| Layer | Technology / Host | Status | URL / Configuration Notes |
|---|---|---|---|
| Frontend | Vercel (React + Vite static build + `frontend/vercel.json`) | Deployed | https://tomato-live-smart-food-dispatch.vercel.app/ (`VITE_API_BASE_URL` points to Render backend) |
| Backend | Render (multi-stage root `Dockerfile`, Java 21, port `10000`) | Deployed | https://tomato-live-backend-cwtp.onrender.com (Health: `/api/health`, Swagger: `/swagger-ui/index.html`) |
| Database | MongoDB Atlas (`tomato_live`, replica set + GridFS `avatars`) | Configured and verified | Transactions enabled via `application-prod.yml`; `MongoConfig` fails fast with no localhost fallback |

## 12. Automated Test Coverage

Verified with `mvn -o -B test` (`51/51` passing, `0` failures, `0` errors, `0` skipped):

- `ApiContractMockMvcTest` (6), `AuthServiceTest` (4), `DispatchServiceTest` (8), `LocationSupportAndEvalTest` (4), `OrderServiceTest` (8), `PaymentWebhookServiceTest` (6), `ProfileControllerMockMvcTest` (4), and `ProfileServiceTest` (11).

## 13. Design Decisions & Trade-Offs

- **MongoDB GridFS instead of third-party image hosts**: Keeps avatars persistent and backed up inside the existing Atlas database without external credentials, local ephemeral disk paths, or Base64 bloat inside user documents.

- **Numeric sequence IDs (`Long`)**: Backed by an atomic MongoDB `counters` collection so identifiers stay integer-compatible with the automated evaluation API contract.
- **MongoDB `2dsphere` instead of Redis GEO**: Avoids dual-write synchronization risk and extra infrastructure while keeping geospatial queries indexed in the single source of truth.
- **Separate `paymentStatus` and `status`**: Mirrors real restaurant workflows where payment confirmation enables acceptance, but the kitchen explicitly accepts or rejects each order.
- **Database-backed `dispatch_jobs`**: Survives backend restarts and coordinates concurrent workers safely using atomic lease locks, unlike in-memory queues.
- **In-memory SSE emitter registry**: Low-latency and simple for single-instance deployment; horizontal multi-instance scaling would require a shared pub/sub broker (such as Redis Pub/Sub) to fan out events across backend replicas.
- **Simplified Haversine ETA**: Predictable and self-contained without third-party routing API costs, at the trade-off of ignoring road distance and live traffic.
- **Database-grounded AI fallback**: Ensures `/api/support/ask` never hallucinates order state or disrupts core ordering flows when Groq is unconfigured or unavailable.
