package com.cenes.availability.service;

import com.cenes.availability.entity.AvailabilityBlock;
import com.cenes.availability.enums.AvailabilitySourceType;
import com.cenes.availability.repository.AvailabilityBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AvailabilityBlockService {

    private final AvailabilityBlockRepository repository;

    public AvailabilityBlockService(AvailabilityBlockRepository repository) {
        this.repository = repository;
    }

    /**
     * Synchronizes an event's owner and accepted attendees.
     * Pending/declined attendees must not be passed in acceptedMemberIds.
     */
    @Transactional
    public void syncInternalEvent(
            UUID eventId,
            UUID ownerId,
            List<UUID> acceptedMemberIds,
            Instant start,
            Instant end) {

        validateInterval(start, end);

        Objects.requireNonNull(eventId, "eventId is required");
        Objects.requireNonNull(ownerId, "ownerId is required");

        String sourceId = eventId.toString();

        Set<UUID> busyUsers = new HashSet<>();

        // Owner is always busy.
        busyUsers.add(ownerId);

        // Only accepted attendees are busy.
        if (acceptedMemberIds != null) {
            acceptedMemberIds.stream()
                    .filter(Objects::nonNull)
                    .forEach(busyUsers::add);
        }

        List<AvailabilityBlock> existingBlocks =
                repository.findBySourceTypeAndSourceId(
                        AvailabilitySourceType.INTERNAL_EVENT,
                        sourceId
                );

        List<AvailabilityBlock> blocksToDelete =
                new ArrayList<>();

        List<AvailabilityBlock> blocksToSave =
                new ArrayList<>();

        for (AvailabilityBlock block : existingBlocks) {

            UUID userId = block.getUserId();

            if (busyUsers.remove(userId)) {

                // Update an existing availability block.
                block.updateTime(start, end);

                blocksToSave.add(block);

            } else {

                // User is no longer attending.
                blocksToDelete.add(block);
            }
        }

        // Create blocks for newly accepted attendees.
        for (UUID userId : busyUsers) {

            blocksToSave.add(
                    new AvailabilityBlock(
                            userId,
                            AvailabilitySourceType.INTERNAL_EVENT,
                            sourceId,
                            start,
                            end
                    )
            );
        }

        if (!blocksToDelete.isEmpty()) {
            repository.deleteAll(blocksToDelete);
        }

        if (!blocksToSave.isEmpty()) {
            repository.saveAll(blocksToSave);
        }
    }

    @Transactional
    public void addAcceptedMember(UUID eventId, UUID userId,
                                  Instant start, Instant end) {
        validateInterval(start, end);
        upsert(userId, AvailabilitySourceType.INTERNAL_EVENT,
            eventId.toString(), start, end);
    }

    @Transactional
    public void removeInternalEventMember(UUID eventId, UUID userId) {
        repository.deleteBySourceTypeAndSourceIdAndUserId(
            AvailabilitySourceType.INTERNAL_EVENT, eventId.toString(), userId
        );
    }

    @Transactional
    public void deleteInternalEvent(UUID eventId) {
        repository.deleteBySourceTypeAndSourceId(
            AvailabilitySourceType.INTERNAL_EVENT, eventId.toString()
        );
    }

    @Transactional
    public void upsertExternalBlock(UUID userId, AvailabilitySourceType sourceType,
                                    String providerEventId, Instant start, Instant end) {
        if (sourceType != AvailabilitySourceType.GOOGLE
                && sourceType != AvailabilitySourceType.OUTLOOK) {
            throw new IllegalArgumentException("External source must be GOOGLE or OUTLOOK");
        }
        validateInterval(start, end);
        upsert(userId, sourceType, providerEventId, start, end);
    }

    @Transactional
    public void deleteExternalBlock(UUID userId, AvailabilitySourceType sourceType,
                                    String providerEventId) {
        if (sourceType != AvailabilitySourceType.GOOGLE
                && sourceType != AvailabilitySourceType.OUTLOOK) {
            throw new IllegalArgumentException("External source must be GOOGLE or OUTLOOK");
        }
        repository.deleteBySourceTypeAndSourceIdAndUserId(
            sourceType, providerEventId, userId
        );
    }

    private void upsert(UUID userId, AvailabilitySourceType sourceType,
                        String sourceId, Instant start, Instant end) {
        AvailabilityBlock block = repository
            .findBySourceTypeAndSourceIdAndUserId(sourceType, sourceId, userId)
            .orElseGet(() -> new AvailabilityBlock(
                userId, sourceType, sourceId, start, end
            ));
        block.updateTime(start, end);
        repository.save(block);
    }

    private void validateInterval(Instant start, Instant end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("Invalid availability interval");
        }
    }
}
