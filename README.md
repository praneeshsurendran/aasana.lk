# aasana.lk

aasana.lk is an event ticketing backend for browsing events, reserving seats, checking out, and validating tickets at the venue. The Maven monorepo uses Java 21, Spring Boot, and PostgreSQL, with Redis for catalog caching and AWS services for seat locks, checkout idempotency, and booking events.

| Service | Port | Responsibility | Environment template |
| --- | --- | --- | --- |
| `event-catalog-service` | `8081` | Events, venues, and ticket tiers | [`.env.example`](backend/event-catalog-service/.env.example) |
| `seat-inventory-service` | `8082` | Seat availability, holds, and confirmations | [`.env.example`](backend/seat-inventory-service/.env.example) |
| `booking-service` | `8083` | Idempotent checkout and booking event publication | [`.env.example`](backend/booking-service/.env.example) |
| `ticket-audit-service` | `8084` | Ticket issuance, QR check-in, audit logs, and dead-letter replay | [`.env.example`](backend/ticket-audit-service/.env.example) |
| `user-auth-service` | `8085` | Local and Google sign-in, profiles, and token issuance | [`.env.example`](backend/user-auth-service/.env.example) |

The `common-contracts` module shares API contracts, request correlation, error handling, and resource server security.

## Build and test

From the repository root, use Java 21 and Maven.

```sh
mvn -f backend/pom.xml clean test
```

To run the full suite, put the PostgreSQL and Redis executables on your `PATH` and use Python 3.10 or newer. The runner starts temporary infrastructure, emulates AWS services with Moto, and exercises all five packaged services end to end.

```sh
cd backend
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r tests/requirements.txt
python tests/verify.py
```

See the [backend test guide](backend/tests/README.md) for integration-only and system-only runs.

## Run the services locally

Build the JARs once from the repository root.

```sh
mvn -f backend/pom.xml -DskipTests package
```

In each service directory, copy its `.env.example` to `.env` and fill in its database and infrastructure settings. For an existing `backend/.env`, copy the relevant settings into each service's `.env`. This example starts the identity service from the repository root.

```sh
cd backend/user-auth-service
test -f .env || cp .env.example .env
# Edit .env before starting the service.
set -a
. ./.env
set +a
export SPRING_PROFILES_ACTIVE=dev
java -jar target/user-auth-service-*.jar
```

Use a separate terminal for each service. Each exposes `GET /actuator/health`.

All five services use the same `JWT_ISSUER`. The four resource servers validate RS256 access tokens against the issuer's `/.well-known/jwks.json`. Set `JWKS_URI` if they reach that endpoint at a different address. Booking uses `SEAT_INVENTORY_BASE_URL` to reach inventory. The environment templates provide loopback values for local development. Set `GOOGLE_CLIENT_ID` if you use Google sign-in.

## Frontend

Run the React storefront and role portals against the backend. See the [frontend setup guide](frontend/README.md).

## Architecture

- [Backend architecture and configuration](docs/backend-architecture-specification.md)
- [Frontend architecture specification](docs/frontend-architecture-specification.md)
