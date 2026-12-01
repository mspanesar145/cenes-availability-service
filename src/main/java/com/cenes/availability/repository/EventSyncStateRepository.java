package com.cenes.availability.repository;

import com.cenes.availability.enums.EventStatus;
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
                    event_status,
                    updated_at
                )
                VALUES (?, -1, 'ACTIVE', NOW())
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
                               event_status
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
                                EventStatus.valueOf(rs.getString("event_status"))
                        ),
                        eventId
                )
        );
    }

    public void update(
            UUID eventId,
            long revision,
            EventStatus eventStatus) {

        int updated = jdbcTemplate.update("""
                UPDATE event_sync_state
                SET last_revision = ?,
                    event_status = ?,
                    updated_at = NOW()
                WHERE event_id = ?
                """,
                revision,
                eventStatus.name(),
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
            EventStatus eventStatus
    ) {}
}