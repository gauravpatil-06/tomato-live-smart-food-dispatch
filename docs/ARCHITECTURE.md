# Tomato Live – Architecture Reference

See the full architecture diagrams and design decisions in [../ARCHITECTURE.md](../ARCHITECTURE.md).

## Quick Summary

- **Auth:** Stateless JWT (`HS256`) + BCrypt password hashing; `ADMIN` cannot be created via public signup.
- **Data:** MongoDB Atlas single source of truth with `2dsphere` index, compound unique indexes, partial unique index, and atomic sequence IDs.
- **Dispatch:** Database-backed `dispatch_jobs` processed asynchronously via `@Async("dispatchExecutor")` + `@Scheduled` poller.
- **Payments:** Raw-body HMAC-SHA256 verification with constant-time comparison and replay window.
- **Tracking:** Server-Sent Events (`SseEmitter`) with reconnect snapshot and Haversine ETA.
- **AI Support:** Grounded exclusively in MongoDB facts; Groq optional with deterministic fallback.
