CREATE TABLE venues (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    city VARCHAR(120) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0)
);

CREATE TABLE events (
    id UUID PRIMARY KEY,
    venue_id UUID NOT NULL REFERENCES venues (id),
    title VARCHAR(200) NOT NULL,
    description VARCHAR(5000),
    event_date TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    organizer_id VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX events_status_event_date_idx ON events (status, event_date);
CREATE INDEX events_event_date_id_idx ON events (event_date, id);
CREATE INDEX events_venue_id_idx ON events (venue_id);

CREATE TABLE ticket_tiers (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events (id),
    name VARCHAR(100) NOT NULL,
    price NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    section_code VARCHAR(40) NOT NULL
);

CREATE INDEX ticket_tiers_event_id_idx ON ticket_tiers (event_id);
