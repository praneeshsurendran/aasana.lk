CREATE TABLE tickets (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL,
    event_id UUID NOT NULL,
    attendee_id VARCHAR(255) NOT NULL,
    seat_id UUID NOT NULL,
    seat_label VARCHAR(100) NOT NULL,
    ticket_code UUID NOT NULL UNIQUE,
    status VARCHAR(12) NOT NULL CHECK (status IN ('ISSUED', 'CHECKED_IN', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    checked_in_at TIMESTAMPTZ,
    UNIQUE (booking_id, seat_id),
    CHECK (status <> 'CHECKED_IN' OR checked_in_at IS NOT NULL)
);

CREATE INDEX tickets_attendee_created_idx ON tickets (attendee_id, created_at DESC, id);

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    event_type VARCHAR(40) NOT NULL,
    aggregate_id UUID NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX audit_logs_aggregate_created_idx ON audit_logs (aggregate_id, created_at DESC, id);
CREATE INDEX audit_logs_created_idx ON audit_logs (created_at DESC, id);

CREATE TABLE dlq_records (
    id UUID PRIMARY KEY,
    sqs_message_id VARCHAR(128) NOT NULL UNIQUE,
    original_topic VARCHAR(512) NOT NULL,
    payload JSONB NOT NULL,
    error_reason TEXT NOT NULL,
    correlation_id VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'REPLAY_PENDING', 'REPLAYED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    replayed_at TIMESTAMPTZ,
    next_attempt_at TIMESTAMPTZ,
    replay_attempts INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX dlq_records_created_idx ON dlq_records (created_at DESC, id);
CREATE INDEX dlq_records_replay_idx ON dlq_records (next_attempt_at, created_at) WHERE status = 'REPLAY_PENDING';
