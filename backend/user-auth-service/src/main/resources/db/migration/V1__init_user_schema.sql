CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255),
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30),
    avatar_url TEXT,
    auth_provider VARCHAR(20) NOT NULL CHECK (auth_provider IN ('LOCAL', 'GOOGLE')),
    provider_id VARCHAR(255),
    role VARCHAR(30) NOT NULL DEFAULT 'ROLE_ATTENDEE'
        CHECK (role IN ('ROLE_ATTENDEE', 'ROLE_ORGANIZER', 'ROLE_VENUE_STAFF', 'ROLE_ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (email = lower(email)),
    CHECK ((auth_provider = 'LOCAL' AND password_hash IS NOT NULL)
        OR (auth_provider = 'GOOGLE' AND provider_id IS NOT NULL AND password_hash IS NULL))
);

CREATE INDEX users_auth_provider_id_idx ON users (auth_provider, provider_id);
CREATE UNIQUE INDEX users_google_subject_idx ON users (provider_id) WHERE provider_id IS NOT NULL;

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CHECK (expires_at > created_at)
);

CREATE INDEX refresh_tokens_user_revoked_idx ON refresh_tokens (user_id, revoked);
