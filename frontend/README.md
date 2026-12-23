# aasana.lk frontend

React 19, Vite 8, TypeScript, and Tailwind CSS v4. The storefront, checkout, and role portals follow the [frontend architecture specification](../docs/frontend-architecture-specification.md).

## Run locally

Use Node.js 20.19+ or 22.12+ and npm.

```sh
cd frontend
npm ci
cp -n .env.example .env
npm run dev
```

Start the backend before opening the frontend. The local environment template routes API requests through Vite to the five Spring Boot services on their development ports. Sign in with an account provisioned for the portal you want to use.

## Connect to the backend

Set `VITE_API_BASE_URL` to the deployed API gateway base, or leave it blank for same-origin routing. During local development, the optional `DEV_*_URL` values in [the environment template](.env.example) route requests through Vite to each Spring Boot service. Vite's dev proxy is only used by the local dev server.

Set `VITE_GOOGLE_CLIENT_ID` to enable Google Sign-In. The Google OAuth client must allow the frontend origin. Session tokens stay in memory. A refresh or new tab requires signing in again.

Attendees reserve their seats before checkout. Checkout shows the earliest expiry and submits the selected seat and hold IDs together. Booking verifies that the holds are active and owned by the attendee before confirming them. Pending bookings poll every two seconds until resolved.

The storefront uses illustrative artwork and title-based categories from the catalog. Event search and category filters run on the server before paging. The venue picker searches and pages by name or city and preserves the chosen venue when moving between pages. Use **My bookings** from **My tickets** to view booking history. The health page reads the configured API health endpoint.

Organizers open **Sales** from **My events**. The dashboard uses confirmed bookings within the selected date range and shows the busiest hour by ticket count and by gross booking value in Sri Lanka time. Seat occupancy uses current inventory and is independent of the sales date range. Set `EVENT_CATALOG_BASE_URL` for booking-service so it can verify event ownership. Gross booking value comes from confirmed bookings. The app has no payment settlement data.

## Verify and build

```sh
npm run typecheck
npm test
npm run build
```

See the [test guide](tests/README.md) to run unit, component, and integration tests separately.

Serve `dist/` with a fallback to `index.html` for SPA routes. Exclude API paths from the SPA fallback when the gateway shares the frontend origin.

## Event artwork

The built-in image generator produced the WebP assets in [public/events](public/events). The prompts described a wide Colombo concert at night with the stage on the right, and a four-panel editorial photo set showing an electronic festival, an acoustic singer, Kandyan theatre, and cricket at dusk. The generated images use fictional event scenes and contain no branding.
