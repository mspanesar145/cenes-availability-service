package com.cenes.availability.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Objects;
import java.util.UUID;

@Repository
public class EventSyncStateRepository {

    private final JdbcTemplate jdbcTemplate;

    public EventSyncStateRepository(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    public void initialize(UUID eventId) {

        jdbcTemplate.update("""
                INSERT INTO event_sync_state (
                    event_id,
                    last_revision,
                    deleted,
                    updated_at
                )
                VALUES (?, -1, FALSE, NOW())
                ON CONFLICT (event_id) DO NOTHING
                """,
                eventId
        );
    }

    public EventSyncState lock(UUID eventId) {

        initialize(eventId);

        return Objects.requireNonNull(
                jdbcTemplate.queryForObject("""
                        SELECT event_id,
                               last_revision,
                               deleted
                        FROM event_sync_state
                        WHERE event_id = ?
                        FOR UPDATE
                        """,
                        (rs, rowNum) -> new EventSyncState(
                                rs.getObject(
                                        "event_id",
                                        UUID.class
                                ),
                                rs.getLong("last_revision"),
                                rs.getBoolean("deleted")
                        ),
                        eventId
                )
        );
    }

    public void update(
            UUID eventId,
            long revision,
            boolean deleted) {

        int updated = jdbcTemplate.update("""
                UPDATE event_sync_state
                SET last_revision = ?,
                    deleted = ?,
                    updated_at = NOW()
                WHERE event_id = ?
                """,
                revision,
                deleted,
                eventId
        );

        if (updated != 1) {
            throw new IllegalStateException(
                    "Event sync state not found: " + eventId
            );
        }
    }

    public record EventSyncState(
            UUID eventId,
            long lastRevision,
            boolean deleted
    ) {}
}