# aasana.lk — Backend Architecture & Engineering Specification

**Project:** aasana.lk (High-Concurrency Event Venue & Seat Reservation Platform)\
**Stack:** Java 21 · Spring Boot 3.4+ · Spring Data JPA · Amazon RDS (PostgreSQL) · Redis · Amazon DynamoDB · AWS EventBridge & SQS · Google Sign-In and aasana.lk JWTs · AWS ECS Fargate · AWS API Gateway

---

## 1. Architectural Overview

**aasana.lk** is a **5-service, event-driven microservices monorepo** (Maven multi-module) engineered to survive flash-sale ticketing spikes without double-booking seats or creating duplicate checkouts.

It combines:

* **Synchronous REST (`@RestController`)** for the latency-sensitive seat-hold and checkout path.
* **Asynchronous Messaging (AWS EventBridge & SQS)** for decoupled ticket issuance, immutable audit logging, and load leveling.
* **Database-per-Service Isolation** across 5 logical PostgreSQL databases on a single Amazon RDS instance, paired with **Amazon DynamoDB** for distributed locking/idempotency and **Redis** for high-read catalog caching.

### Core Services Matrix

| Module / Service | Port | Primary DB (RDS Postgres) | Auxiliary Store / Messaging | Core Responsibility |
| --- | --- | --- | --- | --- |
| **`common-contracts`** | *Library* | — | — | Shared event records, `CorrelationIdFilter`, `GlobalExceptionHandler` (RFC 7807), RBAC constants. |
| **`event-catalog-service`** | `8081` | `event_db` | **Redis** (Cache-Aside) | Event, venue, and ticket tier CRUD; high-throughput paginated browsing & search. |
| **`seat-inventory-service`** | `8082` | `seat_db` | **DynamoDB** (`seat_locks`) | Real-time seat map state (`AVAILABLE`, `HELD`, `BOOKED`) and concurrency-safe 10-min holds. |
| **`booking-service`** | `8083` | `booking_db` | **DynamoDB** (`idempotency_keys`), **EventBridge / SQS** | Idempotent checkout orchestration, resilient seat-lock calls, and event publishing. |
| **`ticket-audit-service`** | `8084` | `ticket_audit_db` | **AWS SQS** + `booking-dlq` | Async QR ticket generation, venue gate check-in, immutable audit logs, and DLQ replay. |
| **`user-auth-service`** | `8085` | `user_db` | Google Sign-In | Local accounts, profiles, role administration, refresh rotation, and JWT/JWKS issuance. |

---

## 2. Complete Monorepo Folder Structure

```text
backend/
├── pom.xml                                        # Parent Maven POM (Java 21, Spring Boot 3.4+, AWS SDK v2, Resilience4j, MapStruct)
├── .gitignore                                    # Shared build and test artifacts
│
├── common-contracts/                              # Shared internal library (no runnable main class)
│   ├── pom.xml
│   └── src/main/java/lk/aasana/common/
│       ├── constants/SecurityRoleConstants.java   # ROLE_ATTENDEE, ROLE_ORGANIZER, ROLE_VENUE_STAFF, ROLE_ADMIN
│       ├── events/
│       │   ├── BookingConfirmedEvent.java         # Java record
│       │   ├── BookingFailedEvent.java            # Java record
│       │   └── SeatHeldEvent.java                 # Java record
│       ├── exception/
│       │   ├── GlobalExceptionHandler.java        # @RestControllerAdvice -> RFC 7807 ProblemDetail
│       │   └── DomainExceptions.java              # SeatAlreadyTakenException, ResourceNotFoundException, etc.
│       └── web/
│           └── CorrelationIdFilter.java           # Extracts/generates X-Correlation-Id into SLF4J MDC
│
├── event-catalog-service/                         # Port 8081 | event_db + Redis
│   ├── .env.example
│   ├── .gitignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/lk/aasana/catalog/
│       │   ├── EventCatalogApplication.java
│       │   ├── config/                            # SecurityConfig, RedisConfig, OpenApiConfig
│       │   ├── controller/                        # EventController, VenueController
│       │   ├── dto/                               # Java records (EventRequest, EventResponse, TierDto)
│       │   ├── entity/                            # Venue, Event, TicketTier
│       │   ├── mapper/                            # MapStruct mappers
│       │   ├── repository/                        # JPA Repositories with JOIN FETCH queries
│       │   └── service/                           # EventService (Cache-Aside + Redis fallback)
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/V1__init_event_schema.sql
│       └── test/java/lk/aasana/catalog/       # JUnit 5 + Mockito + Testcontainers tests
│
├── seat-inventory-service/                        # Port 8082 | seat_db + DynamoDB (seat_locks)
│   ├── .env.example
│   ├── .gitignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/lk/aasana/inventory/
│       │   ├── SeatInventoryApplication.java
│       │   ├── config/                            # SecurityConfig, DynamoDbConfig
│       │   ├── controller/                        # SeatInventoryController
│       │   ├── dto/                               # SeatDto, HoldRequest, HoldResponse, ConfirmRequest
│       │   ├── entity/                            # Seat (@Version), SeatHold
│       │   ├── lock/DynamoDbSeatLockManager.java  # Conditional PutItem / DeleteItem with 10-min TTL
│       │   ├── repository/                        # SeatRepository (atomic SQL UPDATE), SeatHoldRepository
│       │   └── service/                           # SeatInventoryService
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/V1__init_seat_schema.sql
│       └── test/java/lk/aasana/inventory/     # Includes 20-thread parallel seat-hold concurrency test
│
├── booking-service/                               # Port 8083 | booking_db + DynamoDB (idempotency_keys) + SQS/EventBridge
│   ├── .env.example
│   ├── .gitignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/lk/aasana/booking/
│       │   ├── BookingApplication.java
│       │   ├── client/SeatInventoryClient.java    # Spring RestClient + Resilience4j (@CircuitBreaker, @Retry)
│       │   ├── config/                            # SecurityConfig, DynamoDbConfig, RestClientConfig, AwsMessagingConfig
│       │   ├── controller/                        # BookingController
│       │   ├── dto/                               # BookingRequest, BookingResponse
│       │   ├── entity/                            # Booking, BookingSeat
│       │   ├── idempotency/IdempotencyStore.java  # DynamoDB conditional-write store (24h TTL)
│       │   ├── messaging/BookingEventPublisher.java
│       │   ├── repository/                        # BookingRepository
│       │   └── service/                           # BookingService
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/V1__init_booking_schema.sql
│       └── test/java/lk/aasana/booking/
│
├── ticket-audit-service/                          # Port 8084 | ticket_audit_db + SQS Consumer + booking-dlq
│   ├── .env.example
│   ├── .gitignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/lk/aasana/ticketaudit/
│       │   ├── TicketAuditApplication.java
│       │   ├── config/                            # SecurityConfig, SqsConfig
│       │   ├── consumer/
│       │   │   ├── BookingEventConsumer.java      # Idempotent SQS listener (booking-events-queue)
│       │   │   └── BookingDlqConsumer.java        # Poison-pill listener (booking-dlq)
│       │   ├── controller/                        # TicketController, AuditAdminController
│       │   ├── dto/                               # TicketDto, CheckInResponse, AuditLogDto, DlqRecordDto
│       │   ├── entity/                            # Ticket, AuditLog, ProcessedEvent, DlqRecord
│       │   ├── repository/                        # TicketRepository, AuditLogRepository, ProcessedEventRepository, DlqRepository
│       │   └── service/                           # TicketIssuanceService, GateCheckInService, DlqReplayService
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/V1__init_ticket_audit_schema.sql
│       └── test/java/lk/aasana/ticketaudit/
│
└── user-auth-service/                             # Port 8085 | user_db and identity provider
    ├── .env.example
    ├── .gitignore
    ├── Dockerfile
    ├── Dockerfile.dockerignore
    ├── pom.xml
    └── src/
        ├── main/java/lk/aasana/auth/              # Controllers, flows, repositories, JWT signing
        ├── main/resources/application.yml
        ├── main/resources/db/migration/V1__init_user_schema.sql
        └── test/java/lk/aasana/auth/
```

---

## 3. Database-per-Service & Data Modeling

All 5 services share a single **Amazon RDS PostgreSQL** instance for staging cost efficiency, while enforcing strict logical isolation: **5 separate databases**, **5 least-privilege DB users**, and independent **Flyway** migrations (`spring.jpa.hibernate.ddl-auto=validate`). Cross-database joins or foreign keys are strictly forbidden.

### PostgreSQL Schemas

| Database | Dedicated User | Tables & Constraints | Critical Indexes |
| --- | --- | --- | --- |
| **`event_db`** | `event_svc_user` | `venues(id, name, city, capacity)`<br>`events(id, venue_id FK, title, description, event_date, status, organizer_id, created_at)`<br>`ticket_tiers(id, event_id FK, name, price, section_code)` | `(status, event_date)` |
| **`seat_db`** | `seat_svc_user` | `seats(id, event_id, section_code, row_label, seat_number, price, status, version BIGINT)`<br>`seat_holds(id, seat_id FK, user_id, expires_at, status, created_at)` | `UNIQUE (event_id, section_code, row_label, seat_number)`<br>`(event_id, status)` |
| **`booking_db`** | `booking_svc_user` | `bookings(id, attendee_id, event_id, status, total_amount, idempotency_key UNIQUE, correlation_id, created_at)`<br>`booking_seats(id, booking_id FK, seat_id, seat_label, unit_price)` | `(attendee_id, created_at DESC)` |
| **`user_db`** | `user_svc_user` | `users` (unique email and Google subject, role, provider, enabled flag and profile)<br>`refresh_tokens` (unique SHA-256 hash, expiry and revocation, user foreign key with cascade) | Unique email, `(auth_provider, provider_id)`, `(user_id, revoked)` |
| **`ticket_audit_db`** | `audit_svc_user` | `tickets(id, booking_id, event_id, attendee_id, seat_label, ticket_code UNIQUE, status, checked_in_at)`<br>`audit_logs(id, event_id UNIQUE, event_type, aggregate_id, correlation_id, payload JSONB, created_at)`<br>`processed_events(event_id PK, processed_at)`<br>`dlq_records(id, original_topic, payload JSONB, error_reason, status, created_at)` | `(attendee_id)` on `tickets`<br>`(aggregate_id, created_at DESC)` on `audit_logs` |

### Amazon DynamoDB Tables (NoSQL)

1. **`seat_locks`**
   * **Partition Key:** `seatKey` (String, format: `eventId#seatId`)
   * **Attributes:** `lockOwner` (User/Request UUID), `expiresAt` (Epoch seconds, 10-minute checkout hold), `ttl` (DynamoDB TTL attribute for automatic garbage collection).
2. **`idempotency_keys`**
   * **Partition Key:** `idempotencyKey` (String, client UUIDv4)
   * **Attributes:** `bookingId` (UUID), `responsePayload` (JSON), `statusCode` (Number), `ttl` (24-hour auto-expiry).

---

## 4. Architectural & Design Patterns

| Pattern | Implementation in aasana.lk | Why It Matters |
| --- | --- | --- |
| **Layered / Clean Architecture** | Strict unidirectional flow per service: `@RestController` → `@Service` (`@Transactional`) → `Repository`. | Keeps HTTP concerns, business rules, and persistence cleanly decoupled. |
| **DTO & Mapper Pattern** | Immutable Java `record` DTOs mapped via **MapStruct**; JPA `@Entity` objects are never returned by controllers. | Prevents accidental lazy-loading serialization bugs and over-exposure of internal fields. |
| **Cache-Aside (Lazy Loading)** | `event-catalog-service` checks Redis (`event:{id}`) → falls back to RDS on miss → populates Redis (5m TTL + 0–30s jitter) → evicts on write. | Absorbs flash-sale browse spikes before they hit PostgreSQL. |
| **Distributed Lock + Optimistic Locking** | DynamoDB Conditional `PutItem` serializes concurrent seat holds across ECS tasks, backed by Postgres `@Version` and atomic `UPDATE ... WHERE status = 'AVAILABLE'`. | Guarantees zero double-booking even under 100+ simultaneous requests for the same seat. |
| **Idempotency Pattern** | `POST /api/bookings` enforces `Idempotency-Key` in DynamoDB (`24h TTL`); `ticket-audit-service` enforces `processed_events` in Postgres. | Prevents duplicate charges on client retries and duplicate tickets on at-least-once SQS redeliveries. |
| **Circuit Breaker & Jittered Retry** | **Resilience4j** `@CircuitBreaker` + `@Retry` (Exponential Backoff + Full Jitter) on `booking-service` → `seat-inventory-service` calls. | Prevents cascading failures and thundering-herd retry storms during partial outages. |
| **Event-Driven Choreography + DLQ** | `booking-service` publishes `BookingConfirmedEvent` to EventBridge/SQS; `ticket-audit-service` consumes asynchronously with `maxReceiveCount: 3` → `booking-dlq`. | Keeps checkout latency low and isolates poison-pill messages for admin inspection/replay. |
| **Global Exception Handling** | Centralized `@RestControllerAdvice` in `common-contracts` returning **RFC 7807 `ProblemDetail`** with `correlationId`. | Consistent, machine-readable error contracts across all 5 microservices and the React frontend. |

---

## 5. Deep-Dive: Core Engineering Concerns & Implementations

### A. Concurrency & Zero Double-Booking (`seat-inventory-service`)

1. **Acquire Distributed Lock:** Execute DynamoDB `PutItem` on `seat_locks` with:

   ```text
   ConditionExpression: attribute_not_exists(seatKey) OR expiresAt < :now
   ```

   DynamoDB evaluates conditional writes serially per partition key—only 1 concurrent request wins the lock for a given seat.
2. **Atomic SQL State Transition:**

   ```sql
   UPDATE seats
   SET status = 'HELD', version = version + 1
   WHERE id = :seatId AND status = 'AVAILABLE';
   ```

   If `rows_updated == 0`, return `409 Conflict (Seat Already Taken)`.
3. **Confirm or Auto-Expire:** On checkout confirmation, transition seat to `BOOKED` and conditionally delete the lock (`ConditionExpression: lockOwner = :userId`). If the attendee abandons checkout, the 10-minute `expiresAt` lapses and DynamoDB TTL automatically purges the lock.

### B. Idempotency (API & Messaging)

* **REST Checkout (`POST /api/bookings`):** Requires an `Idempotency-Key` header. A request may include a `holds` list with one `{ seatId, holdId }` pair per seat. Booking reads the active holds from inventory using the attendee identity, binds them to the checkout in PostgreSQL, and confirms them as a batch. Each hold can be assigned to only one booking. Requests with seat IDs alone still acquire holds during checkout. `booking-service` attempts a conditional `PutItem` (`attribute_not_exists(idempotencyKey)`) in DynamoDB. If the key already exists, the cached `BookingResponse` is returned immediately without re-invoking `seat-inventory-service` or creating a second booking.
* **Checkout API:** Send `{ "eventId": "<uuid>", "seatIds": ["<uuid>"] }` with a UUIDv4 `Idempotency-Key`. A checkout accepts up to 10 distinct seats. It returns `201` on confirmation, `202` while the outcome is pending, or `409` for a failed checkout or key reuse with a different request. Retry a pending checkout with the same key and seat selection. DynamoDB caches terminal responses for the 24-hour key lifetime, and PostgreSQL retains the unique key with the booking.
* **Inventory and delivery:** Inventory confirms the selected holds in one PostgreSQL transaction. Configure the same `BOOKING_INVENTORY_TOKEN` in both services to reconcile ambiguous confirmations. The booking outbox stores the terminal state and its event in the same database transaction. `BOOKING_EVENT_TRANSPORT=eventbridge` publishes `BookingConfirmedEvent` or `BookingFailedEvent` on the configured bus with source `lk.aasana.booking`. Route these events to `booking-events-queue`. In direct `sqs` mode, booking publishes an EventBridge-compatible envelope to `BOOKING_EVENTS_QUEUE_URL` and includes `X-Correlation-Id` as an SQS message attribute.
* **Existing EventBridge deployments:** Set `BOOKING_EVENT_BUS_NAME` to the deployed bus name and update the event rule to match `lk.aasana.booking`. The ticket service also accepts the previous source for queued messages and DLQ replays.
* **SQS Consumer (`ticket-audit-service`):** Because SQS Standard guarantees *at-least-once* delivery, `BookingEventConsumer` checks and inserts `event_id` into `processed_events` inside the **same `@Transactional` database transaction** that creates the `tickets` and `audit_logs` rows.
* **Venue Gate Check-In (`POST /api/tickets/{ticketCode}/check-in`):** Uses an atomic `UPDATE tickets SET status = 'CHECKED_IN', checked_in_at = NOW() WHERE ticket_code = :code AND status = 'ISSUED'`. A second scan of the same QR code immediately returns `409 Conflict (Already Checked In)`.
* **Ticket QR and replay:** `GET /api/tickets/me` returns the attendee's tickets with a `qrCodeUrl`. That owner-only endpoint serves a PNG which encodes the UUID used for gate check-in. The DLQ listener stores each original body for inspection, including malformed JSON. An admin replay returns `202` when queued. The row becomes `REPLAYED` after SQS accepts the original body, and the booking message ID continues to control ticket deduplication.

**Organizer reporting.** Organizers list their own events through `GET /api/events/mine`. `GET /api/bookings/events/{eventId}/sales?days=30` verifies the caller against catalog ownership via `EVENT_CATALOG_BASE_URL` and reports up to 90 days of confirmed bookings. It returns daily totals, hour-of-day totals, and the peak individual hours by ticket volume and gross booking value. All buckets use Asia/Colombo. Existing confirmed bookings are backfilled from their confirmation outbox timestamps, with booking creation time as a fallback for rows missing a confirmation record.

**Pagination.** Lists of events, owned events, venues, bookings, tickets, users, audit logs, and DLQ records accept zero-based `page` and a `size` up to 100. Responses carry `content`, `page`, `size`, `totalElements`, and `totalPages`. Catalog search matches event title, description, venue name, and venue city, with an optional category filter. Venue search matches name and city. Both searches run before pagination. Seat maps return the complete event layout for exact seat selection, and sales reports return a bounded set of date and hour buckets.

### C. Security Architecture

* **Identity provider:** `user-auth-service` owns users and refresh credentials in `user_db`. Local registration assigns `ROLE_ATTENDEE` and BCrypt hashes passwords. Google sign-in verifies the Google ID token's signature, issuer, expiry, audience, verified email and subject. A previously linked Google subject identifies the account. Linking Google to an existing local account requires its current password in `existingPassword`.
* **Access tokens:** RS256 JWTs expire after 15 minutes. Claims include UUID `sub`, `email`, `name`, `roles`, `iss` (configured by `JWT_ISSUER`), `aud` (default `aasana-api`), and `token_use=access`. The APIs enforce the issuer, audience, token type, lifetime and role claims. They fetch public keys from the configured `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` (`JWKS_URI`). All five services require the same `JWT_ISSUER`. By default, resource servers fetch keys from `$JWT_ISSUER/.well-known/jwks.json`. Set `JWKS_URI` when the resource servers reach the keys at a different address. Set `SEAT_INVENTORY_BASE_URL` to the inventory address reachable from booking. The environment template includes local values.
* **Gateway and keys:** Configure an HTTP API JWT authorizer with `JWT_ISSUER` and `JWT_AUDIENCE`. Route public `GET /.well-known/openid-configuration` and `GET /.well-known/jwks.json` to auth without an authorizer. Publish the issuer and discovery endpoints over HTTPS, and keep the configured issuer and audience consistent across services. Supply matching RSA PEMs through `JWT_PRIVATE_KEY` (PKCS#8) and `JWT_PUBLIC_KEY` (X.509) on every production replica. Only dev can generate an in-memory key when both variables are unset. Use `JWT_PUBLIC_JWKS_URI` if the discovery document needs to advertise a different public key URL.
* **Sessions:** `POST /api/auth/register`, `/login`, and `/google` issue access and refresh tokens. `/refresh` rotates an opaque refresh token with a 30-day lifetime. Only its SHA-256 hash is persisted. Concurrent refreshes of one token have one winner. `/logout` revokes the submitted refresh token. Previously issued access tokens expire on their original schedule.
* **Profiles and role administration:** `GET /api/users/me` reads the JWT owner's profile and `PATCH` updates their full name and phone number. Only admins can list users and use `PATCH /api/admin/users/{id}/role` to assign attendee, organizer, or venue-staff roles. Provision the first admin by setting `users.role` to `ROLE_ADMIN` on a trusted account through privileged database access. Role changes appear in access tokens issued by the next login or refresh. Configure CORS for the React origin at the gateway.
* **Cognito transition:** The new JWT subject is the UUID in `user_db`. Existing Cognito accounts and any historical ownership references require a separate migration before switching a deployed environment.
* **RBAC Matrix:**
  * `ROLE_ATTENDEE`: Browse events, hold seats, place bookings, view own tickets (`attendeeId == jwt.sub`).
  * `ROLE_ORGANIZER`: Create/update events, venues, tiers, and initialize seat maps.
  * `ROLE_VENUE_STAFF`: Validate and check in attendee tickets at venue gates.
  * `ROLE_ADMIN`: View audit trails, inspect and replay `booking-dlq` records.
* **Local Dev Profile (`dev` only):** The four resource services also accept `X-Dev-User` and `X-Dev-Roles` when only `dev` is active. Auth profile and admin endpoints always require a bearer token.
* **Rate Limiting & Encryption:** Per-route throttling at AWS API Gateway (e.g., `50 req/s` on `POST /api/bookings`, `500 req/s` on `GET /api/events`); TLS 1.2+ in transit; AWS KMS encryption at rest for RDS and DynamoDB; zero hardcoded secrets (env vars / AWS Secrets Manager); non-root Docker container users.

### D. Performance & Efficiency (CPU, Memory, DB, Network)

* **Connection Pool Hygiene:** **HikariCP** is capped at `maximum-pool-size: 10` per ECS task so horizontal auto-scaling cannot exhaust RDS PostgreSQL `max_connections`.
* **Eliminating N+1 Queries:** `JOIN FETCH` / `@EntityGraph` on `events → venues/ticket_tiers` and `bookings → booking_seats`; read-only endpoints annotated with `@Transactional(readOnly = true)` to bypass Hibernate dirty-checking.
* **Cache Stampede & Outage Protection:** Random `0–30s` jitter added to the 5-minute Redis TTL prevents synchronized cache expirations. Redis calls are wrapped in `try/catch` so a Redis outage gracefully falls back to RDS PostgreSQL instead of returning `500`.
* **Slim Runtime Footprint:** Multi-stage Dockerfiles compile with Maven and copy only the executable JAR into `eclipse-temurin:21-jre-alpine`.
* **Zero-Cost Private AWS Routing:** ECS Fargate tasks reach DynamoDB via a free **VPC Gateway Endpoint** (avoiding NAT Gateway data transfer fees).

### E. Scalability

* **Stateless Horizontal Scaling:** Zero in-memory HTTP sessions or local state; all 5 services scale independently on **AWS ECS Fargate** behind an internal **Application Load Balancer (ALB)** based on CPU/memory/request-count targets.
* **Independent Scaling Profiles:** During a flash sale, `event-catalog-service` (read-heavy) and `seat-inventory-service` (write-heavy) can scale out independently of `ticket-audit-service`.
* **Async Load Leveling:** SQS buffers `BookingConfirmedEvent` bursts so `ticket-audit-service` processes ticket generation and audit writes at a steady pace without overloading `ticket_audit_db`.

---

## 6. Observability, Testing & Local Development

* **Distributed Tracing:** `CorrelationIdFilter` propagates `X-Correlation-Id` into SLF4J MDC structured JSON logs (shipped to **Amazon CloudWatch**), outgoing `RestClient` headers, and SQS message attributes.
* **Health Checks:** Spring Boot Actuator exposes `/actuator/health` (consumed by ALB target groups) and `/actuator/metrics`.
* **Automated Testing Strategy:**
  * **Unit Tests:** JUnit 5 + Mockito for business logic, mappers, and error handling.
  * **Concurrency Integration Tests:** **Testcontainers** (PostgreSQL) running a 20-thread parallel seat-hold test targeting the same seat to prove exactly 1 succeeds and 19 receive `409 Conflict`.
  * **System Tests:** The [backend verification runner](../backend/tests/README.md) runs all five packaged services with native PostgreSQL and Redis, and local AWS emulation. The suite covers checkout through gate check-in, competing reservations, cache eviction, and dead-letter replay.
  * **Load & Spike Testing:** **k6** scripts targeting live AWS API Gateway endpoints to benchmark Redis cache hit latency, Circuit Breaker behavior, and ECS scaling.
* **No-Docker Local Development:**
  * **RDS PostgreSQL:** Connect directly to the dev RDS instance (Security Group restricted strictly to developer `/32` IP).
  * **DynamoDB, EventBridge, SQS:** Connect directly via AWS SDK v2 using local AWS CLI credentials.
  * **Redis:** Run natively (`brew install redis`) or via a free hosted Redis tier locally; swap to **Amazon ElastiCache** in ECS staging.

### Identity Service Packaging

Build the auth image from the Maven reactor root. Docker reads `user-auth-service/Dockerfile.dockerignore` for this build and matches its patterns against the `backend/` context.

```sh
cd backend
docker build -f user-auth-service/Dockerfile -t aasana-user-auth-service .
```

The auth container runs as a non-root user on port `8085`. Configure PostgreSQL through `USER_DB_URL`, `USER_DB_USERNAME`, and `USER_DB_PASSWORD`. Set `GOOGLE_CLIENT_ID` to the React application's Google OAuth web client ID. Keep signing keys in deployment secrets. Publish discovery and JWKS on the issuer host, and configure the gateway to leave registration, login, Google sign-in, refresh and logout public.
