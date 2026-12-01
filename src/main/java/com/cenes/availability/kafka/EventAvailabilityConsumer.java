package com.cenes.availability.kafka;

import com.cenes.availability.dto.EventAvailabilitySnapshot;
import com.cenes.availability.service.EventSynchronizationService;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.cenes.availability.enums.EventStatus;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class EventAvailabilityConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(
                    EventAvailabilityConsumer.class
            );

    private static final String TOPIC =
            "event.availability.snapshot.v2";

    private final ObjectMapper mapper;

    private final EventSynchronizationService syncService;

    public EventAvailabilityConsumer(
            ObjectMapper mapper,
            EventSynchronizationService syncService) {

        this.mapper = mapper;
        this.syncService = syncService;
    }

    @KafkaListener(topics = TOPIC)
    public void onEventSnapshot(String message) {

        EventAvailabilitySnapshot snapshot =
                deserialize(message);

        validate(snapshot);

        log.debug(
                "Received availability snapshot: " +
                        "eventId={}, messageId={}, revision={}, status={}",
                snapshot.eventId(),
                snapshot.messageId(),
                snapshot.revision(),
                snapshot.eventStatus()
        );

        syncService.synchronize(
                snapshot.messageId(),
                snapshot.eventId(),
                TOPIC,
                snapshot.revision(),
                snapshot.ownerId(),
                snapshot.acceptedMemberIds(),
                snapshot.startTime(),
                snapshot.endTime(),
                snapshot.eventStatus()
        );
    }

    private EventAvailabilitySnapshot deserialize(
            String message) {

        try {

            return mapper.readerFor(EventAvailabilitySnapshot.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .with(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readValue(message);

        } catch (JsonProcessingException ex) {

            throw new IllegalArgumentException(
                    "Unable to deserialize availability snapshot",
                    ex
            );
        }
    }

    private void validate(
            EventAvailabilitySnapshot snapshot) {

        require(snapshot != null,
                "Snapshot is required");

        require(snapshot.messageId() != null,
                "messageId is required");

        require(snapshot.eventId() != null,
                "eventId is required");

        require(snapshot.revision() != null
                        && snapshot.revision() >= 0,
                "Valid revision is required");

        require(snapshot.eventStatus() != null,
                "eventStatus is required");

        if (snapshot.eventStatus() != EventStatus.ACTIVE) {
            return;
        }

        require(snapshot.ownerId() != null,
                "ownerId is required");

        require(snapshot.startTime() != null,
                "startTime is required");

        require(snapshot.endTime() != null,
                "endTime is required");

        require(snapshot.endTime()
                        .isAfter(snapshot.startTime()),
                "endTime must be after startTime");

        require(snapshot.acceptedMemberIds() != null,
                "acceptedMemberIds is required");

        require(snapshot.acceptedMemberIds()
                        .stream()
                        .noneMatch(Objects::isNull),
                "acceptedMemberIds cannot contain null");
    }

    private void require(
            boolean condition,
            String message) {

        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}