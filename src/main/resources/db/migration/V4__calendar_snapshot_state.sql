CREATE TABLE calendar_snapshot_state (
 account_id uuid PRIMARY KEY,
 user_id uuid NOT NULL,
 revision bigint NOT NULL CHECK (revision > 0)
);
