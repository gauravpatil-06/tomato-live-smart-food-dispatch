<div align="center">

# TOMATO LIVE

### Smart Food Order Dispatch & Real-Time Tracking System

A full-stack food delivery platform featuring role-based dashboards, MongoDB geospatial nearest-rider dispatch, Server-Sent Events live tracking, webhook-verified simulated payments, and grounded AI customer support.

An independent full-stack project focused on scalable food delivery, intelligent rider dispatch, and real-time order tracking.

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
- [Live Deployment](#live-deployment)
- [Key Highlights](#key-highlights)
- [User Modules and Features](#user-modules-and-features)
- [Profile Management and GridFS Avatar Storage](#profile-management-and-gridfs-avatar-storage)
- [Application Workflow](#application-workflow)
- [System Architecture](#system-architecture)
- [Smart Rider Dispatch](#smart-rider-dispatch)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Database Architecture](#database-architecture)
- [Installation and Local Setup](#installation-and-local-setup)
- [Environment Variables](#environment-variables)
- [Demo Login Accounts](#demo-login-accounts)
- [API Documentation](#api-documentation)
- [Testing and Production Build](#testing-and-production-build)
- [Security and Reliability](#security-and-reliability)
- [AI Usage Disclosure](#ai-usage-disclosure)
- [Known Limitations](#known-limitations)
- [Deployment Architecture](#deployment-architecture)
- [Future Enhancements](#future-enhancements)

---

## About This Project

TOMATO LIVE connects customers, neighborhood restaurants, delivery riders, and platform administrators in a single real-time food delivery workflow.

The project focuses on solving the core backend engineering challenges of on-demand delivery: preventing duplicate orders and payments, keeping order and payment states strictly separate, dispatching the nearest eligible online rider asynchronously without double-assignment or capacity violations, and streaming live location and status updates to connected clients.

A responsive React frontend sits on top of the Spring Boot API, backed by MongoDB Atlas (`tomato_live`). Local execution works directly with Maven and npm, and the backend is packaged with a multi-stage root `Dockerfile` for Render deployment.

---

## Live Deployment

| Service | Host | URL |
|---|---|---|
| Frontend Web App | Vercel | https://tomato-live-smart-food-dispatch.vercel.app/ |
| Backend REST API | Render | https://tomato-live-backend-cwtp.onrender.com |
| Health Check | Render | https://tomato-live-backend-cwtp.onrender.com/api/health |
| Swagger / OpenAPI UI | Render | https://tomato-live-backend-cwtp.onrender.com/swagger-ui/index.html |
| Database | MongoDB Atlas | `tomato_live` (cloud replica set) |

Note: Free-tier Render instances may spin down during inactivity, so the first request after idle periods can take longer to respond. The frontend Axios client removes short hard timeouts to handle cold starts cleanly.

---

## Key Highlights

- Full-stack food ordering platform with dedicated role-based portals (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`).
- Complete Profile Management across all four roles with persistent profile pictures stored in MongoDB Atlas GridFS (`avatars` bucket), server-side compression, metadata stripping, and `512×512` resizing.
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

## Profile Management and GridFS Avatar Storage

Every authenticated user (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`) has a dedicated **Profile** section inside their dashboard.

### Supported Features

- View and edit permitted profile details: **Full Name**, **Phone Number**, and **Address** (`email`, `role`, `id`, `riderCapacity`, and security fields are read-only and protected).
- Role-specific read-only statistics (`totalOrders` for customers and riders, `menuItemCount` and `restaurantLocation` for restaurants, `riderCapacity` and `activeAssignmentsCount` for riders).
- Upload, preview, replace, and remove profile pictures with automatic sidebar synchronization via `AuthContext`.
- Clean initials fallback whenever no profile picture exists.

### Persistent MongoDB GridFS Pipeline

Profile pictures are stored directly inside **MongoDB Atlas (`tomato_live`)** using **GridFS** (`avatars.files` and `avatars.chunks`) — no external image-hosting service, no local disk files, and no Base64 strings inside user documents.

- **Accepted formats:** JPEG, PNG, and WebP (decoded with pure-Java TwelveMonkeys `imageio-webp:3.15.3`).
- **Upload limit:** Maximum original file size of **2 MB** (`AVATAR_MAX_BYTES=2097152`) and a 25M-pixel decompression-bomb guard.
- **Validation:** Verifies both declared MIME type and actual binary magic bytes before decoding.
- **Resize and compression:** Preserves aspect ratio up to a maximum dimension of **512×512** using bicubic rendering, renders into a fresh `BufferedImage` to strip EXIF/GPS/comment metadata, and encodes opaque images as JPEG (`quality = 0.82`) or transparent images as PNG.
- **Failure safety:** Replaces the user's `avatarGridFsId` reference only after the new GridFS upload succeeds; removes the old GridFS file after the update succeeds, and cleans up the new file on DB failure so the previous avatar is never lost.
- **Authenticated retrieval:** `GET /api/profile/avatar` derives the user strictly from the verified JWT (`@AuthenticationPrincipal AuthenticatedUser`), returns `Content-Type`, `Cache-Control: private, max-age=3600`, and `X-Content-Type-Options: nosniff`, and never exposes internal GridFS IDs. The frontend fetches it as a Blob via Axios so the `Bearer` JWT header is sent securely.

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

Collections stored in MongoDB Atlas (`tomato_live`) include `users`, `menu_items`, `orders`, `rider_assignments`, `rider_locations`, `rider_offers`, `payments`, `payment_webhook_events`, `idempotency_records`, `dispatch_jobs`, `counters`, and GridFS collections `avatars.files` and `avatars.chunks`.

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
| Image Processing | Java ImageIO + TwelveMonkeys `imageio-webp` 3.15.3 | Server-side avatar validation, resizing, metadata stripping, and compression |
| Avatar Storage | MongoDB GridFS (`avatars` bucket) | Persistent compressed profile picture storage inside Atlas |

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
│   │   ├── service/                  # Auth, Order, OrderStateMachine, Profile, AvatarImageProcessor, AvatarStorageService, Support, Eval, Sequence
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
│   │   ├── hooks/                    # useAuthenticatedAvatarUrl (authenticated GridFS blob URL)
│   │   ├── pages/
│   │   │   ├── auth/                 # LoginPage and RegisterPage
│   │   │   ├── profile/              # ProfilePage (shared across all 4 roles)
│   │   │   ├── customer/             # CustomerDashboard
│   │   │   ├── restaurant/           # RestaurantDashboard (incl. Category-wise Menu Manager)
│   │   │   ├── rider/                # RiderDashboard
│   │   │   ├── admin/                # AdminDashboard
│   │   │   └── LandingPage.tsx       # Public home page backed by /api/restaurants/public
│   │   ├── services/                 # api, auth, order, profile, rider, tracking, support, admin
│   │   ├── types/                    # Shared TypeScript interfaces
│   │   └── utils/                    # Formatting, display helpers, and media utilities
│   ├── package.json
│   ├── vercel.json                   # SPA rewrite rule (/(.*) -> /index.html)
│   └── vite.config.ts
├── docs/
│   ├── API.md                        # Detailed REST API documentation
│   └── DATABASE.md                   # MongoDB collection and index reference
├── scripts/
│   └── migrate_local_to_atlas.py     # Local-to-Atlas migration utility
├── .dockerignore
├── Dockerfile                        # Multi-stage Java 21 + Maven build for Render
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
| `avatars.files` / `avatars.chunks` | MongoDB GridFS compressed profile pictures and metadata | Internal `avatarGridFsId` reference on `users` |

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
| `AVATAR_MAX_BYTES` | No | `2097152` | Maximum original avatar upload size in bytes (2 MB) |
| `AVATAR_MAX_DIMENSION` | No | `512` | Maximum resized avatar width/height in pixels |
| `AVATAR_JPEG_QUALITY` | No | `0.82` | JPEG compression quality for opaque avatars |
| `AVATAR_GRIDFS_BUCKET` | No | `avatars` | MongoDB GridFS bucket name for avatar files |

### Frontend (`frontend/.env`)

| Variable | Required | Default | Description |
|---|---|---|---|
| `VITE_API_BASE_URL` | Yes | `http://localhost:8080` | Base URL for backend REST and SSE calls |

---

## Demo Login Accounts

The deployed MongoDB Atlas database (`tomato_live`) contains seeded sample accounts for all four roles so the application can be explored immediately. For security, account passwords are **not** stored in this repository.

| Role | Display Name | Email |
|---|---|---|
| Customer | Aditi Gokhale | `aditi.gokhale@example.in` |
| Restaurant | Spice Villa Kitchen | `ananya.kulkarni@tomatolive.in` |
| Rider | Priyanka More | `priyanka.rider@tomatolive.in` |
| Admin | Tomato Admin | `tomato.admin@tomatolive.in` |

You can also register a new `CUSTOMER`, `RESTAURANT`, or `RIDER` account directly from `/register` (public `ADMIN` registration is blocked by backend security).

---

## API Documentation

Interactive OpenAPI documentation is available at https://tomato-live-backend-cwtp.onrender.com/swagger-ui/index.html (locally at `http://localhost:8080/docs`). For request/response payloads, see [docs/API.md](docs/API.md).

### Health and Authentication

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/health` | Public | Service and live MongoDB connectivity status |
| `POST` | `/api/auth/signup` | Public | Register `CUSTOMER`, `RESTAURANT`, or `RIDER` (`ADMIN` blocked) |
| `POST` | `/api/auth/login` | Public | Authenticate user and return JWT |
| `GET` | `/api/auth/me` | JWT | Fetch authenticated user profile summary from MongoDB |

### Profile Management

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/profile` | JWT | Retrieve the authenticated user's profile and role-specific metadata |
| `PUT` | `/api/profile` | JWT | Update permitted fields (`name`, `phone`, `address`) strictly for the JWT user |
| `POST` | `/api/profile/avatar` | JWT | Validate, compress (max `512×512`), and store avatar in MongoDB GridFS |
| `GET` | `/api/profile/avatar` | JWT | Stream the authenticated user's avatar image with `Content-Type` and cache headers |
| `DELETE` | `/api/profile/avatar` | JWT | Remove the avatar from GridFS and clear the user's internal reference |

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
# Backend test suite (51 tests across 8 test classes)
cd TomatoLive\backend
mvn -o -B test

# Frontend TypeScript check and production bundle
cd TomatoLive\frontend
npm.cmd run build
```

Verified test suites in `backend/src/test/java/com/tomato/` (`51/51` passing, `0` failures, `0` errors, `0` skipped):

- `ApiContractMockMvcTest` (6 tests)
- `AuthServiceTest` (4 tests)
- `DispatchServiceTest` (8 tests)
- `LocationSupportAndEvalTest` (4 tests)
- `OrderServiceTest` (8 tests)
- `PaymentWebhookServiceTest` (6 tests)
- `ProfileControllerMockMvcTest` (4 tests)
- `ProfileServiceTest` (11 tests)

Frontend production build (`npm.cmd run build`) runs `tsc -b && vite build` and passes with `0` errors.

---

## Security and Reliability

- **Password security**: All passwords are hashed using BCrypt before storage and never returned in API responses.
- **JWT & RBAC**: Stateless JWT validation on protected endpoints; public registration strictly blocks the `ADMIN` role.
- **Idempotency**: Compound unique index on `idempotency_records(userId, idempotencyKey)` prevents duplicate order creation under retries or race conditions.
- **Webhook verification**: Raw-body HMAC-SHA256 validation with constant-time comparison (`MessageDigest.isEqual`), timestamp tolerance window, and unique `eventId` storage.
- **Concurrency safety**: Atomic `findAndModify` lease locks, conditional state transitions, partial unique active assignment index, atomic `$expr` capacity reservation, and compensating rollback when transactions are disabled.
- **Secret isolation**: All secrets live in backend environment variables; `.env` is ignored by Git and never exposed to the browser.

---

## AI Usage Disclosure

- **In-app AI feature:** The platform integrates the optional **Groq Chat Completions API** (`llama-3.3-70b-versatile`) strictly on the backend for order-status Q&A (`POST /api/support/ask`). When `GROQ_API_KEY` is not configured or unavailable, the backend returns a deterministic summary strictly derived from MongoDB records (`source = "DATABASE_FALLBACK"`).
- **Development workflow:** AI-assisted coding and documentation tools were used during development for scaffolding, refactoring, test writing, debugging, and documentation review. All builds, automated tests, database migrations, and security checks were executed and verified against the actual codebase.

---

## Known Limitations

- **Simulated payments**: No real payment gateway (such as Razorpay or Stripe) is integrated; checkout triggers a server-signed mock webhook into the HMAC-SHA256 verification flow.
- **ETA model**: Uses straight-line Haversine distance divided by a constant speed (`25 km/h`) rather than road-network routing or live traffic data.
- **Single-instance SSE**: Active `SseEmitter` registries are stored in backend memory per instance; horizontal scaling requires a shared pub/sub layer.
- **Optional Groq AI**: Live LLM responses require a valid `GROQ_API_KEY`; otherwise, `/api/support/ask` returns a deterministic database-backed fallback summary.
- **Render free-tier cold starts**: Idle backend containers may pause and take additional time to respond on the first incoming request.

---

## Deployment Architecture

| Component | Platform | Status | URL |
|---|---|---|---|
| Frontend | Vercel (React + Vite static build + `frontend/vercel.json` SPA rewrites) | Deployed | https://tomato-live-smart-food-dispatch.vercel.app/ |
| Backend | Render (Docker multi-stage Java 21 + Maven build, port `10000`) | Deployed | https://tomato-live-backend-cwtp.onrender.com |
| Database | MongoDB Atlas (`tomato_live`, including GridFS `avatars` bucket) | Configured and verified | Managed cloud cluster |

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

</div>
