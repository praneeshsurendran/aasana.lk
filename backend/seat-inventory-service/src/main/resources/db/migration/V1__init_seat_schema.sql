CREATE TABLE seats (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    section_code VARCHAR(40) NOT NULL,
    row_label VARCHAR(40) NOT NULL,
    seat_number INTEGER NOT NULL CHECK (seat_number > 0),
    price NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    status VARCHAR(12) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX seats_event_coordinate_idx ON seats (event_id, section_code, row_label, seat_number);
CREATE INDEX seats_event_status_idx ON seats (event_id, status);

CREATE TABLE seat_holds (
    id UUID PRIMARY KEY,
    seat_id UUID NOT NULL REFERENCES seats (id),
    user_id VARCHAR(255) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(12) NOT NULL CHECK (status IN ('ACTIVE', 'CONFIRMED', 'RELEASED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL,
    lease_token UUID NOT NULL,
    CHECK (expires_at > created_at)
);

CREATE INDEX seat_holds_seat_id_idx ON seat_holds (seat_id);
CREATE UNIQUE INDEX seat_holds_active_seat_idx ON seat_holds (seat_id) WHERE status = 'ACTIVE';
