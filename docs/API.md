# Tomato Live – REST API Documentation

Interactive Swagger UI is served at **`/docs`** (OpenAPI JSON at `/v3/api-docs`).

All errors use one consistent JSON format:

```json
{
  "timestamp": "2026-12-23T10:30:00",
  "status": 400,
  "error": "BAD_REQUEST",
  "message": "Invalid request data",
  "path": "/api/orders"
}
```

---

## Health

### `GET /api/health`
Public health check returning `{ "status": "UP", "service": "tomato-live", "timestamp": "..." }`.

---

## Authentication

### `POST /api/auth/signup`
Allowed public roles: `CUSTOMER`, `RESTAURANT`, `RIDER`. (`ADMIN` returns `403 Forbidden`.)

```json
{
  "name": "Asha",
  "email": "asha@example.com",
  "password": "StrongPassword123",
  "role": "CUSTOMER"
}
```

### `POST /api/auth/login`
```json
{
  "email": "asha@example.com",
  "password": "StrongPassword123"
}
```
Returns `200 OK` with `{ "token": "...", "tokenType": "Bearer", "expiresInMs": 86400000, "user": { ... } }`.

---

## Orders

### `POST /api/orders`
Header: `Authorization: Bearer <jwt>`, optional `Idempotency-Key: <unique-key>`.

```json
{
  "restaurantId": 2,
  "items": [
    { "name": "Margherita Pizza", "quantity": 1, "unitPrice": 499 }
  ],
  "restaurantLocation": { "lat": 18.5204, "lng": 73.8567 },
  "deliveryLocation": { "lat": 18.5314, "lng": 73.8446 },
  "deliveryAddress": "FC Road, Pune"
}
```
Returns `201 Created` on first request, `200 OK` with the existing order for duplicate `Idempotency-Key`.

### `GET /api/orders/{id}`
Returns order details (customer, owning restaurant, assigned rider, or admin only).

### `POST /api/orders/{id}/status`
```json
{
  "status": "READY",
  "reason": "Optional cancellation reason"
}
```
Transition rules:
- `PLACED → ACCEPTED` requires confirmed payment (`paymentStatus == SUCCEEDED`).
- `ACCEPTED → READY` enqueues asynchronous rider dispatch.
- `READY → PICKED_UP → DELIVERED` allowed only for the assigned rider (or admin).
- `CANCELLED` allowed only from `PLACED`, `ACCEPTED`, or `READY`.

### `GET /api/orders/{id}/track`
Server-Sent Events (`text/event-stream`). Accepts `Authorization: Bearer <jwt>` or `?token=<jwt>` query param.
Sends an initial `SNAPSHOT` event on connect, then `LOCATION_UPDATE` / `STATUS_UPDATE` / `RIDER_ASSIGNED` events.

```json
{
  "type": "LOCATION_UPDATE",
  "orderId": 101,
  "riderId": 15,
  "status": "PICKED_UP",
  "lat": 18.5204,
  "lng": 73.8567,
  "etaMinutes": 8,
  "timestamp": "2026-12-23T10:35:00Z"
}
```

---

## Riders

### `POST /api/riders/{id}/location`
```json
{
  "lat": 18.5204,
  "lng": 73.8567
}
```
Updates the rider's latest location and broadcasts live ETA updates for active orders.

### `GET /api/riders/{id}/offers`
Returns valid non-expired `PENDING` offers:

```json
{
  "offers": [
    {
      "offer_id": 10,
      "order_id": 101
    }
  ]
}
```

### `POST /api/riders/{id}/offers/{offerId}/accept`
Atomically claims the pending offer, checks expiry (`expiresAt > now`), reserves rider capacity, creates an active assignment (protected by partial unique index), and assigns the rider to the order.

---

## Payment Webhook

### `POST /api/payments/webhook`
Required header: `X-Signature: t=<unix_seconds>,v1=<hex_hmac_sha256>`  
Signature input: `"<t>.<exact raw request body>"` signed with `PAYMENT_WEBHOOK_SECRET`.

```json
{
  "id": "payment_event_001",
  "type": "payment.succeeded",
  "data": {
    "order_id": 101,
    "amount": 499
  }
}
```

Rejects invalid signatures (`401`), expired timestamps (`401`), duplicate event IDs (`409`), and mismatched amounts (`422`).

---

## AI Customer Support

### `POST /api/support/ask`
```json
{
  "order_id": 101,
  "question": "Where is my order?"
}
```
Returns real database state, delay classification (`NO_DELAY`, `PAYMENT_DELAY`, `RESTAURANT_PREPARATION_DELAY`, `RIDER_ASSIGNMENT_DELAY`, `RIDER_TRAVEL_DELAY`, `UNKNOWN_REASON`), and answer from Groq (`source: "GROQ"`) or safe fallback (`source: "DATABASE_FALLBACK"`).

---

## Evaluation Hooks

### `POST /api/eval/actors`
Requires `EVAL_MODE=true` (returns `403` when disabled).

Request:
```json
{
  "riders": 5,
  "restaurants": 2,
  "customers": 3,
  "near": { "lat": 18.5204, "lng": 73.8567 },
  "rider_capacity": 2
}
```

Response:
```json
{
  "riders": [{ "id": 1, "token": "jwt-token", "capacity": 2 }],
  "restaurants": [{ "id": 2, "token": "jwt-token" }],
  "customers": [{ "id": 3, "token": "jwt-token" }]
}
```
