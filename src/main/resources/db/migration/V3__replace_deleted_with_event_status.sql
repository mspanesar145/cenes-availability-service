ALTER TABLE event_sync_state ADD COLUMN event_status VARCHAR(20);
UPDATE event_sync_state SET event_status = CASE WHEN deleted THEN 'DELETED' ELSE 'ACTIVE' END;
ALTER TABLE event_sync_state ALTER COLUMN event_status SET NOT NULL;
ALTER TABLE event_sync_state ADD CONSTRAINT ck_event_sync_status CHECK (event_status IN ('ACTIVE', 'CANCELLED', 'DELETED'));
ALTER TABLE event_sync_state DROP COLUMN deleted;
