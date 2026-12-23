# aasana.lk — Frontend Architecture & Engineering Specification

**Project:** aasana.lk (High-Concurrency Sri Lankan Event Ticketing & Seat Reservation Platform)\
**Visual Inspiration:** [mytickets.lk](https://mytickets.lk/)\
**Stack:** React 19 · Vite 8 · TypeScript (Strict) · Tailwind CSS v4 · React Router v7 · TanStack Query · Zustand · Axios · Zod · `@react-oauth/google` · AWS S3 + CloudFront (OAC)

---

## 1. Architectural Overview

The **aasana.lk** frontend is a modern, role-based **Single Page Application (SPA)** engineered for high-concurrency flash-sale ticketing events. It separates **server state** (TanStack Query), **client UI state** (Zustand), and **raw HTTP transport** (Axios) into strict architectural layers, while using **Atomic Design** for reusable UI primitives and **Role-Based Feature Modules** for lazy-loaded portals.

### Core Architectural Principles

* **Strict Layer Separation:** Raw HTTP logic (`src/api/`) contains zero React or Query hooks; data-fetching hooks (`src/queries/`) wrap the API layer; UI components consume hooks and stores cleanly.
* **Resilient Flash-Sale UX:** Built-in idempotent checkout, 10-minute live seat-hold countdowns, `409 Conflict` seat-collision handling, and smart booking-status polling.
* **Live API Integration:** The storefront and role portals use the Spring Boot APIs. Vite proxies local requests to the configured service addresses. Automated tests isolate API calls in the test suites.

---

## 2. Visual Direction & UI Design System (Inspired by MyTickets.lk)

### Brand Identity & Color Palette

* **Marketplace Aesthetic:** High-energy Sri Lankan entertainment marketplace with bold event poster imagery and crisp readability.
* **Surfaces:**
  * Deep Slate / Navy (`#0B1120` / `#111827`) for sticky headers, hero banners, and footers.
  * Crisp Light Canvas (`#F8FAFC` / `#FFFFFF`) for event grids, checkout forms, and dashboards.
* **Accents & CTAs:**
  * **Primary Brand Accent:** Electric Blue (`#2563EB`) for active states, selected seats, and navigation highlights.
  * **High-Conversion CTAs:** Crimson / Rose (`#E11D48`) for `"Buy Tickets"` and `"Lock Seats & Checkout"` buttons.
* **Localization & Formatting:**
  * Currency formatted strictly in **Sri Lankan Rupees** (`LKR 3,500`, `From LKR 2,500`).
  * Prominent Sri Lankan venue pills (*Nelum Pokuna*, *Lotus Tower*, *BMICH*, *Sugathadasa Stadium*) and floating date badges (`24 JAN`).

### Key Storefront & Interactive Layouts

1. **Marketplace Homepage (`HomePage`):**
   * **Sticky Navbar:** `aasana.lk` branding, category quick links (`Events`, `Concerts`, `Theatre`, `Sports`), global search trigger, role-specific portal link, and `Sign In` / user avatar menu.
   * **Full-Width Hero Carousel:** Featured event banners with dark gradient overlays, event metadata, and primary `Buy Tickets` CTA.
   * **Floating Search & Category Bar:** Keyword search (event, artist, venue) + horizontally scrollable category pills (`All Events`, `Concerts`, `Theatre`, `Sports`, `Comedy`, `Festivals`).
   * **Responsive 4-Column Event Grid:** "Featured Events" and "Upcoming Events" sections with `rounded-2xl` poster cards (`3:4` / `16:9`), date/venue metadata, starting LKR price, and direct booking CTA.
2. **Interactive Seat Selection (`SeatSelectionPage` & `InteractiveSeatMap`):**
   * Curved **STAGE** banner at the top of the venue floor plan.
   * Grouped sections & pricing tiers (e.g., `VIP Front — LKR 12,000`, `Gold — LKR 7,500`, `Balcony — LKR 4,000`) with row labels (`A`, `B`, `C`...) and clickable `SeatNode` icons.
   * **Color-Coded Seat Legend:**
     * **Available:** Emerald / Outline (clickable)
     * **Selected:** Electric Blue (`#2563EB`)
     * **Held (by another user):** Amber (disabled)
     * **Booked:** Slate / Gray (disabled)
   * **Hover Tooltips:** Displays `Section VIP • Row A • Seat 04 • LKR 12,000`.
   * **Sticky Summary Panel:** Lists selected seat labels, LKR subtotal, live 10-minute `HoldCountdownTimer`, and `"Lock Seats & Checkout"` action.

---

## 3. Complete Folder Structure

```text
frontend/
├── index.html
├── package.json
├── tsconfig.json                              # Strict TypeScript config
├── vite.config.ts                             # Vite 8 + Tailwind v4 + chunking config
├── .env.example                               # VITE_API_BASE_URL, VITE_GOOGLE_CLIENT_ID, DEV_*_URL
├── vitest.config.ts                           # Separate unit, component, and integration projects
├── tests/                                     # Test suites and shared browser setup
└── src/
    ├── main.tsx                               # Entry point
    ├── index.css                              # Tailwind CSS v4 imports & theme tokens
    │
    ├── app/                                   # Application Shell
    │   ├── App.tsx
    │   ├── providers.tsx                      # GoogleOAuthProvider + QueryClientProvider + Toaster
    │   └── router.tsx                         # React Router v7 + React.lazy routes + <RoleGuard>
    │
    ├── api/                                   # Raw HTTP Layer ONLY (zero React/Query code)
    │   ├── client.ts                          # Axios instance + Auth, Correlation-Id, Idempotency & 401 Refresh interceptors
    │   ├── auth.api.ts                        # /api/auth/login, register, google, refresh, logout
    │   ├── event.api.ts                       # /api/events, /api/venues
    │   ├── seat.api.ts                        # /api/events/{id}/seats, /api/seats/hold|confirm|release
    │   ├── booking.api.ts                     # /api/bookings, /api/bookings/me
    │   └── ticketAudit.api.ts                 # /api/tickets/me, check-in, /api/audit/logs|dlq
    │
    ├── queries/                               # TanStack Query Hooks (Server State)
    │   ├── queryKeys.ts                       # Centralized hierarchical query key factory
    │   ├── useEventQueries.ts                 # Cached event listings & details
    │   ├── useSeatQueries.ts                  # Seat map fetching + hold mutations
    │   ├── useBookingQueries.ts               # Checkout mutation + useBookingPolling(bookingId)
    │   └── useTicketAuditQueries.ts           # Attendee QR tickets, gate check-in, admin DLQ replay
    │
    ├── components/                            # Shared Atomic Design System
    │   ├── atoms/
    │   │   ├── Button.tsx
    │   │   ├── Input.tsx
    │   │   ├── Badge.tsx
    │   │   ├── Spinner.tsx
    │   │   ├── StatusPill.tsx
    │   │   └── SeatNode.tsx                   # Memoized individual seat button
    │   ├── molecules/
    │   │   ├── SearchBar.tsx
    │   │   ├── PriceTag.tsx                   # LKR currency formatter
    │   │   ├── HoldCountdownTimer.tsx         # 10-minute live countdown
    │   │   ├── FormField.tsx
    │   │   ├── QrTicketCard.tsx
    │   │   └── GoogleSignInButton.tsx         # Wraps @react-oauth/google
    │   ├── organisms/
    │   │   ├── Navbar.tsx
    │   │   ├── HeroCarousel.tsx
    │   │   ├── EventCard.tsx
    │   │   ├── InteractiveSeatMap.tsx         # Stage + sections + rows + legend
    │   │   ├── DataTable.tsx
    │   │   ├── BookingTimeline.tsx
    │   │   └── Footer.tsx
    │   └── templates/
    │       ├── StorefrontLayout.tsx
    │       ├── DashboardLayout.tsx
    │       └── AuthLayout.tsx
    │
    ├── features/                              # Role-Based Lazy-Loaded Feature Modules
    │   ├── auth/
    │   │   ├── LoginPage.tsx                  # Email/Password + Continue with Google
    │   │   ├── RegisterPage.tsx
    │   │   └── RoleGuard.tsx                  # Route-level RBAC enforcement
    │   ├── attendee/                          # ROLE_ATTENDEE
    │   │   ├── HomePage.tsx
    │   │   ├── EventDetailsPage.tsx
    │   │   ├── SeatSelectionPage.tsx
    │   │   ├── CheckoutPage.tsx
    │   │   └── MyTicketsPage.tsx
    │   ├── organizer/                         # ROLE_ORGANIZER
    │   │   ├── OrganizerDashboardPage.tsx
    │   │   ├── EventSalesPage.tsx             # Confirmed value, sales peaks, and live occupancy
    │   │   ├── SalesBarChart.tsx
    │   │   ├── EventFormModal.tsx
    │   │   └── TierPricingPanel.tsx
    │   ├── venue-staff/                       # ROLE_VENUE_STAFF
    │   │   ├── GateCheckInPage.tsx
    │   │   └── TicketVerifierPanel.tsx        # VALID / ALREADY_CHECKED_IN / INVALID feedback
    │   └── admin/                             # ROLE_ADMIN
    │       ├── AuditTrailPage.tsx
    │       ├── DlqInspectorModal.tsx
    │       ├── UserManagementPage.tsx         # Role promotion (PATCH /api/admin/users/{id}/role)
    │       └── SystemHealthPage.tsx
    │
    ├── store/                                 # Client State (Zustand)
    │   ├── useAuthStore.ts                    # accessToken, refreshToken, user, role, logout()
    │   └── useSeatSelectionStore.ts           # selectedSeats[], holdExpiresAt, idempotencyKey
    │
    ├── types/                                 # TypeScript Interfaces (Matching Java record DTOs)
    │   ├── auth.types.ts
    │   ├── event.types.ts
    │   ├── seat.types.ts
    │   ├── booking.types.ts
    │   ├── ticketAudit.types.ts
    │   └── problemDetail.types.ts             # RFC 7807 error contract
    │
    └── utils/                                 # Pure Helper Functions
        ├── constants.ts
        ├── formatters.ts                      # LKR currency & Sri Lanka date/time formatting
        ├── idempotency.ts                     # Deterministic UUIDv4 key management per checkout attempt
        └── validators.ts                      # Zod schemas
```

---

## 4. State Management & Data-Fetching Architecture

### Server State (TanStack Query)

* **Centralized Key Factory (`queryKeys.ts`):** Prevents cache key typos and enables surgical invalidation (e.g., invalidating `['seats', eventId]` immediately after a `409 Conflict` or successful hold).
* **Smart Booking Polling (`useBookingPolling`):**
  * After `POST /api/bookings` returns `PENDING`, `useBookingPolling(bookingId)` polls `GET /api/bookings/{id}` every **2,000 ms**.
  * Automatically halts polling (`refetchInterval: false`) the moment the booking reaches a terminal state (`CONFIRMED` or `FAILED`), preventing wasted network requests and backend load.
* **Stale-While-Revalidate:** Event catalog queries use a `staleTime` of 2–5 minutes (matching Redis cache TTL) so navigating back to the homepage renders instantaneously without redundant API calls.

### Client State (Zustand)

* Kept strictly lean—only stores ephemeral UI state that does not belong in the server cache:
  * `useAuthStore`: Active session (`accessToken`, `refreshToken`, `user`, `role`).
  * `useSeatSelectionStore`: Currently selected seat IDs, active 10-minute `holdExpiresAt` timestamp, and the current checkout `idempotencyKey`.

---

### Organizer sales

The organizer portal lists events owned by the authenticated user through `GET /api/events/mine`. Each event has a sales dashboard backed by `GET /api/bookings/events/{eventId}/sales?days=30`. The dashboard charts daily ticket sales and gross booking value, shows the actual peak hours in Sri Lanka time, and reads current section occupancy from seat inventory.

### Paginated lists

The marketplace keeps the page, keyword, and category in the URL and resets to page one when a filter changes. The backend applies filters before pagination. The organizer venue picker searches page by page and keeps its selected venue when the result page changes. Organizer events, booking history, tickets, users, audit logs, and dead-letter records use the totals returned by their APIs.

## 5. Core Engineering Patterns & Edge-Case Handling

### A. Idempotent Checkout Flow

1. When the attendee enters `CheckoutPage`, a deterministic UUIDv4 `Idempotency-Key` is generated and stored in `useSeatSelectionStore` for that specific checkout attempt.
2. The Axios request interceptor attaches `Idempotency-Key: <uuid>` to `POST /api/bookings`.
3. The submit button is immediately disabled while `isPending` is true.
4. If a network drop or timeout occurs and the user clicks "Retry", the **exact same `Idempotency-Key`** is resent—ensuring `booking-service` returns the cached result instead of double-charging.
5. The key is cleared only after the booking succeeds or the user modifies their seat selection.

### B. Seat-Collision (`409 Conflict`) & Hold Expiry

The frontend holds each selected seat before checkout and displays the earliest expiry returned by inventory. Checkout sends the seat IDs and a matching `holds` list of `{ seatId, holdId }` pairs. Booking verifies the holds with inventory and confirms them as a batch.


* If two attendees click the same seat simultaneously, the losing request receives an RFC 7807 `409 Conflict` response.
* The frontend displays a clear toast notification (*"Seat A-04 was just reserved by another attendee"*), removes the seat from `useSeatSelectionStore`, and immediately invalidates the `['seats', eventId]` query to refresh the map.
* If the 10-minute `HoldCountdownTimer` reaches `00:00`, the checkout button locks, the selection is cleared, and the user is prompted to re-select seats.

### C. Distributed Tracing & Standardized Errors

* **Request Tracing:** Every outgoing Axios request injects a fresh UUIDv4 `X-Correlation-Id` header so frontend errors can be traced directly to Spring Boot MDC logs in Amazon CloudWatch.
* **RFC 7807 `ProblemDetail` Normalization:** The Axios response interceptor normalizes backend errors (`title`, `detail`, `status`, `correlationId`) into a typed `ApiError` object, displaying user-friendly messages alongside the `correlationId` for support debugging.

---

## 6. Security Architecture

* **Local Auth + Sign in with Google:**
  * Supports Email/Password login & registration against `user-auth-service` (`Port 8085`).
  * Integrates `@react-oauth/google` (`GoogleOAuthProvider`) to obtain a Google `credential` (ID Token) and exchange it via `POST /api/auth/google` for `aasana.lk`'s own RS256 Access JWT + Refresh Token.
* **Automatic `401` Refresh-Token Rotation:**
  * When an API call returns `401 Unauthorized`, the Axios response interceptor pauses concurrent failing requests in a queue, calls `POST /api/auth/refresh` once, updates `useAuthStore` with the rotated token pair, and transparently replays the queued requests.
  * If refresh fails (token revoked/expired), it clears `useAuthStore` and redirects to `/login`.
* **Role-Based Access Control (RBAC):**
  * `<RoleGuard allowedRoles={[...]}>` protects all portal routes (`ROLE_ATTENDEE`, `ROLE_ORGANIZER`, `ROLE_VENUE_STAFF`, `ROLE_ADMIN`).
  * `Navbar` conditionally renders only permitted navigation links.
  * Frontend RBAC is strictly a UX guard; all actual authorization is enforced server-side by Spring Security `@PreAuthorize`.
* **Input Validation & XSS Hygiene:**
  * All forms (registration, event creation, checkout, gate check-in) are validated client-side with **Zod** schemas before submission.
  * Zero usage of `dangerouslySetInnerHTML`; React's default escaping prevents reflected/stored XSS.

---

## 7. Performance, Efficiency & Scalability

* **Route-Level Code Splitting:** Every role portal (`attendee`, `organizer`, `venue-staff`, `admin`) is loaded via `React.lazy()` and `<Suspense>`. An attendee buying concert tickets never downloads the Admin DLQ Inspector or Organizer Event Builder bundles.
* **Seat Map Rendering Optimization:** Large venues can have 500–2,000+ seats. `SeatNode` is wrapped in `React.memo` with stable callback references (`useCallback`) so selecting one seat does not re-render the entire venue grid.
* **Media & Asset Efficiency:** Event poster images use native `loading="lazy"`, explicit `aspect-ratio` containers (preventing Cumulative Layout Shift / CLS), and responsive sizing.
* **Zero-Server Global Scalability (AWS S3 + CloudFront):**
  * Production Vite builds (`dist/`) are hosted in a **private Amazon S3 bucket** served globally via **Amazon CloudFront** with **Origin Access Control (OAC)**.
  * Hashed JS/CSS assets (`assets/index-[hash].js`) are cached at CloudFront edge locations with `Cache-Control: public, max-age=31536000, immutable`.
  * `index.html` is served with `Cache-Control: no-cache` so users always receive the latest deployment immediately.
  * CloudFront Custom Error Responses map `403` and `404` to `/index.html` (`200 OK`) to support React Router client-side routing on deep links.

---

## 8. Testing & CI/CD Pipeline

* **Automated Testing:**
  * Run `npm run test:unit` for utility tests in Node, `npm run test:components` for UI behavior in jsdom, and `npm run test:integration` for the seat-hold query with a mocked API. All suites live under [`frontend/tests/`](../frontend/tests/README.md) and run together with `npm test`.
  * **Type Safety:** `tsc --noEmit` enforced in CI to catch DTO mismatches early.
* **GitHub Actions Deployment:**
  1. Trigger on push to `main` (scoped to `frontend/**`).
  2. Run `npm ci` → `npm run typecheck` → `npm run test` → `npm run build`.
  3. Sync `dist/` to Amazon S3 (`aws s3 sync --delete`).
  4. Invalidate CloudFront `/index.html` cache so the new release goes live in seconds.