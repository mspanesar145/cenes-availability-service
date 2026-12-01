package com.cenes.availability.service;

import com.cenes.availability.enums.EventStatus;
import com.cenes.availability.repository
        .ProcessedMessageRepository;

import com.cenes.availability.repository
        .EventSyncStateRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class EventSynchronizationService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    EventSynchronizationService.class
            );

    private final ProcessedMessageRepository processedMessages;

    private final EventSyncStateRepository syncStates;

    private final AvailabilityBlockService blockService;

    public EventSynchronizationService(
            ProcessedMessageRepository processedMessages,
            EventSyncStateRepository syncStates,
            AvailabilityBlockService blockService) {

        this.processedMessages = processedMessages;
        this.syncStates = syncStates;
        this.blockService = blockService;
    }

    @Transactional
    public void synchronize(
            UUID messageId,
            UUID eventId,
            String eventType,
            long revision,
            UUID ownerId,
            List<UUID> acceptedMemberIds,
            Instant startTime,
            Instant endTime,
            EventStatus eventStatus) {

        Objects.requireNonNull(messageId);
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(eventType);
        Objects.requireNonNull(eventStatus);

        if (revision < 0) {
            throw new IllegalArgumentException(
                    "Invalid event revision"
            );
        }

        // Step 1: Persistent duplicate detection.
        boolean registered = processedMessages.tryRegister(
                messageId,
                eventId,
                eventType
        );

        if (!registered) {

            log.debug(
                    "Ignoring duplicate message: {}",
                    messageId
            );

            return;
        }

        // Step 2: Serialize processing for this event.
        EventSyncStateRepository.EventSyncState state =
                syncStates.lock(eventId);

        // Step 3: Ignore outdated revisions.
        if (revision <= state.lastRevision()) {

            log.debug(
                    "Ignoring stale event: {}, revision: {}, latest: {}",
                    eventId,
                    revision,
                    state.lastRevision()
            );

            return;
        }

        // Step 4: Prevent deleted event resurrection.
        if (state.eventStatus() == EventStatus.DELETED) {

            log.warn(
                    "Ignoring message for deleted event: {}",
                    eventId
            );

            return;
        }

        // Step 5: Apply the complete snapshot.
        if (eventStatus != EventStatus.ACTIVE) {

            blockService.deleteInternalEvent(eventId);

        } else {

            Objects.requireNonNull(ownerId);
            Objects.requireNonNull(acceptedMemberIds);

            blockService.syncInternalEvent(
                    eventId,
                    ownerId,
                    acceptedMemberIds,
                    startTime,
                    endTime
            );
        }

        // Step 6: Persist latest applied revision.
        syncStates.update(
                eventId,
                revision,
                eventStatus
        );

        log.info(
                "Synchronized event: {}, revision: {}, status: {}",
                eventId,
                revision,
                eventStatus
        );
    }
}