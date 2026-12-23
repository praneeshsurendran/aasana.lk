CREATE TABLE bookings (
    id UUID PRIMARY KEY,
    attendee_id VARCHAR(255) NOT NULL,
    event_id UUID NOT NULL,
    status VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED')),
    total_amount NUMERIC(14, 2) NOT NULL CHECK (total_amount >= 0),
    idempotency_key UUID NOT NULL UNIQUE,
    correlation_id VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    confirmation_deadline TIMESTAMPTZ,
    failure_code VARCHAR(40),
    attempt_token UUID,
    attempt_until TIMESTAMPTZ,
    reconcile_after TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX bookings_attendee_created_idx ON bookings (attendee_id, created_at DESC, id);
CREATE INDEX bookings_reconcile_idx ON bookings (reconcile_after) WHERE status = 'PENDING';

CREATE TABLE booking_seats (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings (id),
    seat_id UUID NOT NULL,
    seat_label VARCHAR(100),
    unit_price NUMERIC(12, 2) CHECK (unit_price >= 0),
    UNIQUE (booking_id, seat_id)
);

CREATE TABLE booking_outbox (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings (id),
    event_type VARCHAR(40) NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    published_at TIMESTAMPTZ,
    UNIQUE (booking_id)
);

CREATE INDEX booking_outbox_pending_idx ON booking_outbox (next_attempt_at, created_at) WHERE published_at IS NULL;
