package com.cenes.availability.dto;

import com.cenes.availability.enums.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventAvailabilitySnapshot(

        UUID messageId,

        UUID eventId,

        UUID ownerId,

        Long revision,

        String eventType,

        String visibility,

        Instant startTime,

        Instant endTime,

        List<UUID> acceptedMemberIds,

        EventStatus eventStatus,

        Instant occurredAt

) {}