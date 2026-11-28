package com.cenes.availability.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class ProcessedMessageRepository {

    private final JdbcTemplate jdbcTemplate;

    public ProcessedMessageRepository(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean tryRegister(
            UUID messageId,
            UUID eventId,
            String eventType) {

        int inserted = jdbcTemplate.update("""
                INSERT INTO processed_messages (
                    message_id,
                    event_id,
                    event_type,
                    processed_at
                )
                VALUES (?, ?, ?, NOW())
                ON CONFLICT (message_id) DO NOTHING
                """,
                messageId,
                eventId,
                eventType
        );

        return inserted == 1;
    }
}