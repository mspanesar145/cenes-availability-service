CREATE TABLE processed_messages (
                                    message_id UUID PRIMARY KEY,
                                    event_id UUID NOT NULL,
                                    event_type VARCHAR(100) NOT NULL,
                                    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_processed_messages_processed_at
    ON processed_messages (processed_at);

CREATE INDEX idx_processed_messages_event_id
    ON processed_messages (event_id);


CREATE TABLE event_sync_state (
                                  event_id UUID PRIMARY KEY,
                                  last_revision BIGINT NOT NULL DEFAULT -1,
                                  deleted BOOLEAN NOT NULL DEFAULT FALSE,
                                  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                  CONSTRAINT ck_event_sync_revision
                                      CHECK (last_revision >= -1)
);