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
    public void syncInternalEvent(UUID eventId, UUID ownerId,
                                  List<UUID> acceptedMemberIds,
                                  Instant start, Instant end) {
        validateInterval(start, end);
        String sourceId = eventId.toString();

        repository.deleteBySourceTypeAndSourceId(
            AvailabilitySourceType.INTERNAL_EVENT, sourceId
        );

        Set<UUID> busyUsers = new HashSet<>();
        busyUsers.add(ownerId);
        if (acceptedMemberIds != null) {
            acceptedMemberIds.stream().filter(Objects::nonNull).forEach(busyUsers::add);
        }

        List<AvailabilityBlock> blocks = busyUsers.stream()
            .map(userId -> new AvailabilityBlock(
                userId, AvailabilitySourceType.INTERNAL_EVENT, sourceId, start, end
            ))
            .toList();

        repository.saveAll(blocks);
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
