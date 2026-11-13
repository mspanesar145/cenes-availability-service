CREATE TABLE availability_blocks (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_id VARCHAR(255) NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_availability_interval CHECK (end_time > start_time),
    CONSTRAINT uk_availability_source_user UNIQUE (source_type, source_id, user_id)
);

CREATE INDEX idx_availability_user_start_end
    ON availability_blocks (user_id, start_time, end_time);

CREATE INDEX idx_availability_source
    ON availability_blocks (source_type, source_id);
