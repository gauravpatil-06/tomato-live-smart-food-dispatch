<div align="center">

# TOMATO LIVE

### Smart Food Order Dispatch & Real-Time Tracking System

A full-stack food delivery platform featuring role-based dashboards, MongoDB geospatial nearest-rider dispatch, Server-Sent Events live tracking, webhook-verified simulated payments, and grounded AI customer support.

Developed for the **AccioJob India AI Open Round 2 – Software Engineer (Backend) Challenge**.

<p>
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.4.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 3.4.5" />
  <img src="https://img.shields.io/badge/React-18-61DAFB?style=for-the-badge&logo=react&logoColor=172033" alt="React 18" />
  <img src="https://img.shields.io/badge/TypeScript-5.8-3178C6?style=for-the-badge&logo=typescript&logoColor=white" alt="TypeScript 5.8" />
  <img src="https://img.shields.io/badge/Vite-6-646CFF?style=for-the-badge&logo=vite&logoColor=white" alt="Vite 6" />
  <img src="https://img.shields.io/badge/MongoDB_Atlas-tomato__live-47A248?style=for-the-badge&logo=mongodb&logoColor=white" alt="MongoDB Atlas" />
  <img src="https://img.shields.io/badge/Spring_Security-JWT-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white" alt="Spring Security and JWT" />
  <img src="https://img.shields.io/badge/Maven-Build-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white" alt="Maven" />
  <img src="https://img.shields.io/badge/Tailwind_CSS-4-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white" alt="Tailwind CSS 4" />
</p>

</div>

---

## Table of Contents

- [About This Project](#about-this-project)
- [Key Highlights](#key-highlights)
- [User Modules and Features](#user-modules-and-features)
- [Application Workflow](#application-workflow)
- [System Architecture](#system-architecture)
- [Smart Rider Dispatch](#smart-rider-dispatch)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Database Architecture](#database-architecture)
- [Installation and Local Setup](#installation-and-local-setup)
- [Environment Variables](#environment-variables)
- [API Documentation](#api-documentation)
- [Testing and Production Build](#testing-and-production-build)
- [Security and Reliability](#security-and-reliability)
- [Known Limitations](#known-limitations)
- [Deployment Architecture](#deployment-architecture)
- [Future Enhancements](#future-enhancements)

---

## About This Project

TOMATO LIVE connects customers, neighborhood restaurants, delivery riders, and platform administrators in a single real-time food delivery workflow.

The project focuses on solving the core backend engineering challenges of on-demand delivery: preventing duplicate orders and payments, keeping order and payment states strictly separate, dispatching the nearest eligible online rider asynchronously without double-assignment or capacity violations, and streaming live location and status updates to connected clients.

A responsive React frontend sits on top of the Spring Boot API, backed by MongoDB Atlas (`tomato_live`), with no Docker dependency required for local execution.

---

## Key Highlights

- Full-stack food ordering platform with dedicated role-based portals (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`).
- Stateless JWT authentication with BCrypt password hashing and live profile sync (`GET /api/auth/me`).
- Live public restaurant and menu catalog (`GET /api/restaurants/public`) synchronized with MongoDB Atlas without exposing owner emails.
- Category-wise Restaurant Menu Manager with category dropdown selection, custom categories, filter pills, and grouped display.
- Asynchronous smart nearest-rider dispatch powered by MongoDB `2dsphere` geospatial queries and explicit Haversine sorting.
- Atomic rider capacity enforcement and partial unique active assignment index preventing double-booking.
- Real-time GPS tracking and offer notifications streamed over Server-Sent Events (`SseEmitter`).
- Idempotent order creation using compound unique `Idempotency-Key` records.
- Raw-body HMAC-SHA256 payment webhook verification with timestamp replay protection and duplicate event rejection.
- Grounded AI customer support (`POST /api/support/ask`) with delay reason classification and deterministic database fallback.
- Admin Operations Console with account-type classification (`SEEDED`, `REGISTERED`, `EVALUATION`, `VERIFICATION`), exact Atlas totals, rider fleet monitoring, and webhook audit views.
- Verified MongoDB Atlas (`tomato_live`) integration with replica-set transaction support.

---

## User Modules and Features

### 1. Customer Module

- Browse live branded restaurants and menu items fetched from MongoDB Atlas (`GET /api/restaurants/public`).
- Filter kitchens by food category or search query, with Veg/Non-Veg indicators and inline quantity controls.
- Manage cart subtotal, delivery address, and checkout with idempotency protection (`Idempotency-Key`).
- Confirm orders via the simulated payment action (`POST /api/orders/{id}/pay`), clearly separated from restaurant acceptance.
- View order history, cancel eligible orders with confirmation modal, and monitor live status timelines.
- Track assigned rider coordinates, status events, and Haversine ETA in real time via SSE (`GET /api/orders/{id}/track`).
- Ask questions about live order status, payment, rider assignment, and ETA via AI Order Support.

### 2. Restaurant Owner Module

- View incoming paid orders, preparing orders, active dispatch status, completed deliveries, and paid revenue KPIs.
- Accept or reject paid `PLACED` orders and mark `ACCEPTED` orders as `READY` to trigger asynchronous rider dispatch.
- Configure pickup coordinates manually or via browser geolocation, automatically retrying eligible unassigned `READY` orders.
- Retry dispatch safely for `EXHAUSTED` orders without losing offer history.
- Publish dishes via the **Category-wise Menu Manager** (dropdown category selector with optional custom category, filter pills, and category-grouped cards).
- Review order status distribution charts powered by Recharts.

### 3. Delivery Rider Module

- Mobile-first interface with an online/offline availability toggle and race-guarded GPS polling every 5 seconds.
- View current delivery capacity progress (`activeAssignmentsCount / capacity`), latest GPS coordinates, and delivered order value.
- Receive live delivery offers via SSE (`GET /api/riders/{id}/events`) with a 30-second expiry countdown bar.
- Accept or reject offers; rejections and timeouts automatically rotate the order to the next nearest eligible rider.
- Move assigned deliveries through `PICKED_UP` and `DELIVERED`, releasing rider capacity upon completion.

### 4. Admin Operations Console

- Complete visibility across all MongoDB Atlas records with exact counts preserved.
- Account Breakdown bar separating `SEEDED`, `REGISTERED`, `EVALUATION`, and `VERIFICATION` accounts.
- Recent Orders monitor displaying actual customer names, restaurant names, rider names, account type badges, and statuses.
- Rider Fleet table showing online/offline state, capacity utilization, coordinates, emails, and account types.
- Payment Events table showing processed webhook audit records.
- Live health check badge (`GET /api/health`) and Recharts order status visualizations.

---

## Application Workflow

Payment status and order status remain strictly separate. A successful payment webhook sets `paymentStatus` to `SUCCEEDED` while the order stays `PLACED` until the restaurant explicitly accepts it.

```mermaid
flowchart TD
    A["Customer"] --> B["Browse Restaurants and Menus"]
    B --> C["Select Food and Add to Cart"]
    C --> D["Place Order (POST /api/orders, status = PLACED)"]
    D --> E["Simulated Payment (paymentStatus = SUCCEEDED)"]
    E --> F["Restaurant Accepts Order (status = ACCEPTED)"]
    F --> G["Food Preparation"]
    G --> H["Restaurant Marks READY (status = READY)"]
    H --> I["Smart Dispatch (dispatch_jobs, async)"]
    I --> J["Rider Assignment (atomic offer accept)"]
    J --> K["Order Pickup (status = PICKED_UP)"]
    K --> L["Live Tracking via SSE (GPS + ETA)"]
    L --> M["Order Delivered (status = DELIVERED, capacity released)"]
```

Cancellation is permitted only before `PICKED_UP` (`PLACED`, `ACCEPTED`, or `READY`).

---

## System Architecture

```mermaid
flowchart LR
    subgraph Frontend["Frontend (React + Vite + TypeScript)"]
        UI["Role Dashboards and Public Catalog"]
        Ctx["AuthContext (JWT + /api/auth/me)"]
        SSEClient["EventSource SSE Client"]
    end

    subgraph Backend["Backend (Java 21 + Spring Boot 3.4.5)"]
        Sec["Spring Security + JWT Filter"]
        Ctrl["REST Controllers"]
        Ord["OrderService + StateMachine"]
        Disp["DispatchService (Async Engine)"]
        Track["TrackingService (SSE)"]
        Pay["PaymentWebhookService"]
        AI["SupportService"]
    end

    subgraph Data["Database and External API"]
        Mongo["MongoDB Atlas (tomato_live)"]
        Groq["Groq API (Optional)"]
    end

    UI --> Ctx
    Ctx -->|"REST + Bearer JWT"| Sec
    Sec --> Ctrl
    Ctrl --> Ord
    Ctrl --> Disp
    Ctrl --> Pay
    Ctrl --> AI
    Ctrl --> Track

    Ord -->|"READY enqueues job"| Disp
    Ord --> Mongo
    Disp -->|"2dsphere + Haversine"| Mongo
    Pay --> Mongo
    AI --> Mongo
    AI -.->|"HTTPS when key configured"| Groq

    Ord --> Track
    Disp --> Track
    Pay --> Track
    Track -.->|"SSE: order and rider streams"| SSEClient
    SSEClient --> UI
```

Collections stored in MongoDB Atlas (`tomato_live`) include `users`, `menu_items`, `orders`, `rider_assignments`, `rider_locations`, `rider_offers`, `payments`, `payment_webhook_events`, `idempotency_records`, `dispatch_jobs`, and `counters`.

For detailed state diagrams, concurrency guarantees, and trade-offs, see [ARCHITECTURE.md](ARCHITECTURE.md).

---

## Smart Rider Dispatch

When a paid order moves to `READY`, dispatch runs asynchronously outside the HTTP request lifecycle:

1. `DispatchService` upserts a persistent `dispatch_jobs` record in MongoDB Atlas and dispatches work on `dispatchExecutor` (`core=4, max=12, queue=200`).
2. Workers atomically lease due jobs using `lockedBy` and `lockedUntil` (default 15 seconds) so concurrent workers cannot double-process the same order.
3. Origin coordinates resolve from the order's restaurant location, falling back to the restaurant user's `defaultLocation` and then delivery location.
4. Eligible riders are queried via MongoDB `2dsphere` (`geoNear`, default `10.0 km` radius) requiring `online = true` and a GPS update within the last `60` seconds.
5. Already-attempted riders and riders at full capacity (`activeAssignmentsCount >= riderCapacity`) are excluded, and remaining candidates are sorted nearest-first using the Haversine formula.
6. An offer is created with a `30`-second expiry (`expiresAt = now + 30s`) and streamed to the rider dashboard via SSE.
7. If an offer expires or the rider rejects it, the dispatch job immediately rotates to the next eligible candidate.
8. If no rider is eligible, the job retries every `5` seconds for up to `12` attempts before transitioning to `EXHAUSTED` with a clear `failureReason` (`NO_ELIGIBLE_RIDERS` or `MISSING_RESTAURANT_COORDINATES`).

```mermaid
flowchart TD
    R["Order becomes READY"] --> J["Upsert DispatchJob (PENDING)"]
    J --> L["Atomic Lease Lock"]
    L --> G["Query 2dsphere: Online (<= 60s) within 10 km"]
    G --> S["Exclude Attempted and Full-Capacity Riders; Haversine Sort"]
    S -->|"Candidate found"| O["Create RiderOffer (30s expiry)"]
    O --> W{"Accepted in time?"}
    W -->|"Yes"| A["Atomic Assign + Reserve Capacity"]
    W -->|"Rejected or Expired"| J
    S -->|"None available"| T{"Attempts < 12?"}
    T -->|"Yes"| P["Retry in 5 seconds"]
    P --> J
    T -->|"No"| X["Mark EXHAUSTED (Manual Retry Available)"]
```

---

## Technology Stack

| Layer | Technology | Purpose |
|---|---|---|
| Frontend | React 18, TypeScript 5.8, Vite 6 | Single-page application and build tooling |
| Styling & UI | Tailwind CSS v4, Lucide React, Sonner | Responsive design system, icons, and toast notifications |
| Routing & Data | React Router v7, Axios | Protected role routes and centralized REST API client |
| Visualization | Recharts 2 | Order status and distribution charts |
| Backend | Java 21, Spring Boot 3.4.5, Maven | Core REST API, scheduling, async execution, and actuator |
| Security | Spring Security, JJWT 0.12.6, BCrypt | Stateless JWT auth, RBAC, and password hashing |
| Database | MongoDB Atlas (`tomato_live`) | Cloud persistence, `2dsphere` geospatial queries, and transactions |
| Live Updates | Server-Sent Events (`SseEmitter`, `EventSource`) | Real-time order tracking and rider offer streams |
| AI Support | Groq Chat Completions API (optional) | Order Q&A with deterministic database-grounded fallback |
| API Docs | Springdoc OpenAPI 2.8.6 | Interactive Swagger UI served at `/docs` |
| Testing | JUnit 5, Mockito, Spring Boot Test, MockMvc | Automated unit and API contract tests |

---

## Project Structure

```text
TomatoLive/
├── backend/                          # Java 21 + Spring Boot 3.4.5 API
│   ├── src/main/java/com/tomato/
│   │   ├── config/                   # AppProperties, AsyncConfig, MongoConfig, OpenApiConfig
│   │   ├── controller/               # REST & SSE controllers (9 controllers)
│   │   ├── dispatch/                 # DispatchService (async nearest-rider engine)
│   │   ├── dto/                      # Request and response DTOs
│   │   ├── entity/                   # MongoDB document models
│   │   ├── enums/                    # OrderStatus, OfferStatus, PaymentStatus, UserRole
│   │   ├── exception/                # GlobalExceptionHandler and ApiException
│   │   ├── location/                 # RiderLocationService and GeoUtils (Haversine)
│   │   ├── payment/                  # PaymentWebhookService (HMAC-SHA256)
│   │   ├── repository/               # Spring Data MongoDB repositories
│   │   ├── security/                 # SecurityConfig, JwtService, JwtAuthenticationFilter
│   │   ├── service/                  # Auth, Order, OrderStateMachine, Support, Eval, Sequence
│   │   └── tracking/                 # TrackingService (SSE emitter registry)
│   ├── src/main/resources/           # application.yml and application-prod.yml
│   ├── src/test/java/com/tomato/     # JUnit 5, Mockito, and MockMvc test suites
│   └── pom.xml                       # Maven build descriptor
├── frontend/                         # React 18 + Vite 6 + TypeScript UI
│   ├── src/
│   │   ├── components/
│   │   │   ├── common/               # Footer, ProtectedRoute, SmartImage, StatCard, StatusBadge, UiFeedback
│   │   │   ├── layout/               # DashboardLayout
│   │   │   ├── orders/               # OrderTimeline
│   │   │   └── tracking/             # LiveTrackingPanel and AiSupportChat
│   │   ├── context/                  # AuthContext (JWT + /api/auth/me sync)
│   │   ├── pages/
│   │   │   ├── auth/                 # LoginPage and RegisterPage
│   │   │   ├── customer/             # CustomerDashboard
│   │   │   ├── restaurant/           # RestaurantDashboard (incl. Category-wise Menu Manager)
│   │   │   ├── rider/                # RiderDashboard
│   │   │   ├── admin/                # AdminDashboard
│   │   │   └── LandingPage.tsx       # Public home page backed by /api/restaurants/public
│   │   ├── services/                 # api, auth, order, rider, tracking, support, admin
│   │   ├── types/                    # Shared TypeScript interfaces
│   │   └── utils/                    # Formatting, display helpers, and media utilities
│   ├── package.json
│   └── vite.config.ts
├── docs/
│   ├── API.md                        # Detailed REST API documentation
│   └── DATABASE.md                   # MongoDB collection and index reference
├── scripts/
│   ├── migrate_local_to_atlas.py     # Local-to-Atlas migration utility
│   └── seed_atlas_demo_data.py       # Idempotent demo data seeder
├── ARCHITECTURE.md                   # Detailed architecture & design trade-offs
├── .env.example                      # Safe environment variable template
├── .gitignore
└── README.md
```

---

## Database Architecture

TOMATO LIVE uses **MongoDB Atlas** with database name **`tomato_live`**.

| Collection | Purpose | Key Indexes / Constraints |
|---|---|---|
| `users` | Customers, restaurants, riders, and admin accounts | Unique `email`; index on `role`; `defaultLocation` GeoJSON point |
| `menu_items` | Restaurant food items and INR pricing | Linked via `restaurantId` |
| `orders` | Order items, `Decimal128` totals, coordinates, separate `status` and `paymentStatus` | References `customerId`, `restaurantId`, `riderId` |
| `idempotency_records` | Duplicate-order prevention | Compound unique `(userId, idempotencyKey)` |
| `rider_locations` | Latest rider GPS coordinates and online flag | `_id = riderId`; `2dsphere` index on `location` |
| `dispatch_jobs` | Durable async dispatch queue and lease locks | `orderId`, `status`, `nextRunAt`, `lockedBy`, `lockedUntil` |
| `rider_offers` | Time-limited rider delivery offers | Lookup by `(riderId, status, expiresAt)` |
| `rider_assignments` | Active and historical assignments | Partial unique `idx_unique_active_order_assignment` on `orderId` where `active = true` |
| `payments` | Confirmed payment records | Unique `orderId` |
| `payment_webhook_events` | Webhook audit trail and deduplication | `_id = eventId` (unique) |
| `counters` | Atomic numeric sequence IDs (`Long`) | `_id = collectionName`, `$inc: { seq: 1 }` |

Transactions are enabled via `MONGODB_TRANSACTIONS_ENABLED=true` on replica-set deployments such as MongoDB Atlas. Connection settings are read strictly from environment variables with no hardcoded credentials and no silent localhost fallback.

See [docs/DATABASE.md](docs/DATABASE.md) for full schema documentation.

---

## Installation and Local Setup

### Prerequisites

- Java 21 (JDK 21)
- Apache Maven 3.9+
- Node.js 18+ and npm
- MongoDB Atlas cluster with database `tomato_live`

No Docker installation is required.

### 1. Clone the Repository

```powershell
git clone <your-repository-url>
cd TomatoLive
```

### 2. Configure MongoDB Atlas and Environment Variables

Copy `.env.example` to `.env` in `TomatoLive/` and replace the placeholders with your actual values (never commit `.env`):

```powershell
Copy-Item .env.example .env
```

For the frontend, create `frontend/.env` with:

```env
VITE_API_BASE_URL=http://localhost:8080
```

### 3. Run the Spring Boot Backend (`http://localhost:8080`)

Load environment variables from `.env` (or set them in your shell) and run Maven:

```powershell
cd backend
$env:MONGODB_URI="<your-mongodb-atlas-uri>"
$env:MONGODB_DATABASE="tomato_live"
$env:MONGODB_TRANSACTIONS_ENABLED="true"
$env:JWT_SECRET="<random-secret-at-least-32-characters>"
$env:PAYMENT_WEBHOOK_SECRET="<your-webhook-secret>"
$env:EVAL_MODE="true"
$env:CORS_ALLOWED_ORIGINS="http://localhost:5173"
$env:SERVER_PORT="8080"
mvn spring-boot:run "-Dspring-boot.run.profiles=prod"
```

### 4. Run the React Frontend (`http://localhost:5173`)

Open a second PowerShell terminal:

```powershell
cd TomatoLive\frontend
npm.cmd install
npm.cmd run dev
```

### 5. Local Application URLs

| Service | URL |
|---|---|
| Frontend Web App | http://localhost:5173 |
| Backend REST API | http://localhost:8080 |
| Health Endpoint | http://localhost:8080/api/health |
| Swagger / OpenAPI UI | http://localhost:8080/docs |

---

## Environment Variables

Use `.env.example` as the template. Never commit `.env` or share real secrets.

### Backend

| Variable | Required | Default | Description |
|---|---|---|---|
| `SERVER_PORT` | No | `8080` | HTTP server port |
| `MONGODB_URI` | Yes | None | MongoDB Atlas SRV connection string (database `tomato_live`) |
| `MONGODB_DATABASE` | No | `tomato_live` | Target MongoDB database name |
| `MONGODB_TRANSACTIONS_ENABLED` | No | `true` | Enables replica-set transactions via `TransactionTemplate` |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173` | Comma-separated allowed frontend origins |
| `JWT_SECRET` | Yes | None | Signing secret (minimum 32 random characters) |
| `JWT_EXPIRATION_MS` | No | `86400000` | JWT validity duration in milliseconds (24h) |
| `PAYMENT_WEBHOOK_SECRET` | Yes | None | HMAC-SHA256 secret used for webhook verification |
| `PAYMENT_WEBHOOK_TOLERANCE_SECONDS` | No | `300` | Allowed timestamp skew for replay protection |
| `EVAL_MODE` | No | `false` | Enables `POST /api/eval/actors` when set to `true` |
| `DISPATCH_RADIUS_KM` | No | `10.0` | Nearby rider search radius in kilometers |
| `DISPATCH_OFFER_TIMEOUT_SECONDS` | No | `30` | Pending rider offer expiry duration |
| `RIDER_OFFLINE_SECONDS` | No | `60` | Seconds without GPS ping before rider is treated offline |
| `RIDER_AVG_SPEED_KMH` | No | `25.0` | Constant urban speed used for Haversine ETA |
| `DISPATCH_POLL_INTERVAL_MS` | No | `2000` | Scheduled dispatch poller interval |
| `DISPATCH_LOCK_DURATION_SECONDS` | No | `15` | Atomic dispatch job lease timeout |
| `GROQ_API_KEY` | No | Blank | Groq API key for AI support (fallback used if blank) |
| `GROQ_MODEL` | No | `llama-3.3-70b-versatile` | Groq model identifier |
| `GROQ_API_URL` | No | `https://api.groq.com/openai/v1/chat/completions` | Groq Chat Completions URL |
| `GROQ_TIMEOUT_MS` | No | `10000` | HTTP timeout for Groq API calls |

### Frontend (`frontend/.env`)

| Variable | Required | Default | Description |
|---|---|---|---|
| `VITE_API_BASE_URL` | Yes | `http://localhost:8080` | Base URL for backend REST and SSE calls |

---

## API Documentation

Interactive OpenAPI documentation is available at `http://localhost:8080/docs`. For request/response payloads, see [docs/API.md](docs/API.md).

### Health and Authentication

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/health` | Public | Service and live MongoDB connectivity status |
| `POST` | `/api/auth/signup` | Public | Register `CUSTOMER`, `RESTAURANT`, or `RIDER` (`ADMIN` blocked) |
| `POST` | `/api/auth/login` | Public | Authenticate user and return JWT |
| `GET` | `/api/auth/me` | JWT | Fetch authenticated user profile from MongoDB |

### Orders

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/orders` | `CUSTOMER` / `ADMIN` | Create order (supports `Idempotency-Key` header) |
| `GET` | `/api/orders` | JWT | List orders visible to the authenticated role |
| `GET` | `/api/orders/{id}` | JWT (owner/admin) | Retrieve order details |
| `POST` | `/api/orders/{id}/status` | Role-scoped | Advance order status following the strict state machine |
| `POST` | `/api/orders/{id}/pay` | `CUSTOMER` / `ADMIN` | Trigger server-signed simulated payment webhook |
| `POST` | `/api/orders/{id}/dispatch/retry` | Role-scoped | Safely retry dispatch for eligible unassigned `READY` orders |

### Restaurants and Menu

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/restaurants/public` | Public | Branded active restaurants and available menus (no owner emails) |
| `GET` | `/api/restaurants` | JWT | All registered restaurants and available menus |
| `GET` | `/api/restaurants/{id}/menu` | JWT | List menu items for a restaurant |
| `POST` | `/api/restaurants/menu` | `RESTAURANT` / `ADMIN` | Publish a menu item |
| `POST` | `/api/restaurants/{id}/location` | `RESTAURANT` / `ADMIN` | Set pickup coordinates and retry waiting `READY` orders |

### Rider and Dispatch

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/riders/{id}/location` | `RIDER` / `ADMIN` | Update latest rider latitude/longitude and broadcast SSE |
| `GET` | `/api/riders/{id}/status` | `RIDER` / `ADMIN` | Rider online status, coordinates, and capacity |
| `POST` | `/api/riders/{id}/offline` | `RIDER` / `ADMIN` | Mark rider offline explicitly |
| `GET` | `/api/riders/{id}/offers` | `RIDER` / `ADMIN` | Fetch valid pending delivery offers |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | `RIDER` / `ADMIN` | Atomically accept offer and assign rider |
| `POST` | `/api/riders/{id}/offers/{offerId}/reject` | `RIDER` / `ADMIN` | Reject offer and rotate to next eligible rider |

### Payments, Tracking, AI Support, Admin, and Evaluation

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/payments/webhook` | HMAC-SHA256 | Verify raw-body `X-Signature`, prevent replays/duplicates, update `paymentStatus` |
| `GET` | `/api/orders/{id}/track` | JWT (owner/admin) | Live order tracking stream (`text/event-stream`) |
| `GET` | `/api/riders/{id}/events` | `RIDER` / `ADMIN` | Live rider offer stream (`text/event-stream`) |
| `POST` | `/api/support/ask` | JWT (owner/admin) | Delay classification and grounded AI support answer |
| `GET` | `/api/admin/overview` | `ADMIN` | Full platform metrics, account breakdown, orders, riders, and webhooks |
| `POST` | `/api/eval/actors` | Public if `EVAL_MODE=true` | Create evaluation actors and return valid JWT tokens |

---

## Testing and Production Build

Automated tests use **JUnit 5**, **Mockito**, **Spring Boot Test**, and **MockMvc**.

```powershell
# Backend test suite (36 tests across 6 test classes)
cd TomatoLive\backend
mvn -o test

# Frontend TypeScript check and production bundle
cd TomatoLive\frontend
npm.cmd run build
```

Test suites in `backend/src/test/java/com/tomato/`:

- `ApiContractMockMvcTest` (6 tests)
- `AuthServiceTest` (4 tests)
- `DispatchServiceTest` (8 tests)
- `LocationSupportAndEvalTest` (4 tests)
- `OrderServiceTest` (8 tests)
- `PaymentWebhookServiceTest` (6 tests)

---

## Security and Reliability

- **Password security**: All passwords are hashed using BCrypt before storage and never returned in API responses.
- **JWT & RBAC**: Stateless JWT validation on protected endpoints; public registration strictly blocks the `ADMIN` role.
- **Idempotency**: Compound unique index on `idempotency_records(userId, idempotencyKey)` prevents duplicate order creation under retries or race conditions.
- **Webhook verification**: Raw-body HMAC-SHA256 validation with constant-time comparison (`MessageDigest.isEqual`), timestamp tolerance window, and unique `eventId` storage.
- **Concurrency safety**: Atomic `findAndModify` lease locks, conditional state transitions, partial unique active assignment index, atomic `$expr` capacity reservation, and compensating rollback when transactions are disabled.
- **Secret isolation**: All secrets live in backend environment variables; `.env` is ignored by Git and never exposed to the browser.

---

## Known Limitations

- **Simulated payments**: No real payment gateway (such as Razorpay or Stripe) is integrated; checkout triggers a server-signed mock webhook into the HMAC-SHA256 verification flow.
- **ETA model**: Uses straight-line Haversine distance divided by a constant speed (`25 km/h`) rather than road-network routing or live traffic data.
- **Single-instance SSE**: Active `SseEmitter` registries are stored in backend memory per instance; horizontal scaling requires a shared pub/sub layer.
- **Optional Groq AI**: Live LLM responses require a valid `GROQ_API_KEY`; otherwise, `/api/support/ask` returns a deterministic database-backed fallback summary.
- **Pending cloud deployment**: Frontend and backend hosting are planned; local execution against MongoDB Atlas is verified.

---

## Deployment Architecture

| Component | Platform | Status |
|---|---|---|
| Frontend | Vercel (React + Vite static build) | Planned |
| Backend | Railway (Spring Boot / Java 21) | Planned |
| Database | MongoDB Atlas (`tomato_live`) | Configured and verified |

No public production deployment URLs are claimed yet.

---

## Future Enhancements

- Integration with a live payment gateway (Razorpay or Stripe) alongside the existing webhook verifier.
- Road-network routing and live traffic-aware ETA estimation.
- Redis Pub/Sub or message-broker-backed SSE fan-out for multi-instance backend scaling.
- Menu item edit, delete, and availability toggle endpoints for restaurant owners.
- Interactive live map visualization for customer tracking and rider navigation.

---

<div align="center">

Built with Java, Spring Boot, React, TypeScript and MongoDB Atlas.

**AccioJob India AI Open Round 2**

</div>
