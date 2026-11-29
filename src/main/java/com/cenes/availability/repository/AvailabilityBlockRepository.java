package com.cenes.availability.repository;

import com.cenes.availability.entity.AvailabilityBlock;
import com.cenes.availability.enums.AvailabilitySourceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AvailabilityBlockRepository extends JpaRepository<AvailabilityBlock, UUID> {

    @Query("""
        SELECT DISTINCT b.userId
        FROM AvailabilityBlock b
        WHERE b.userId IN :userIds
          AND b.startTime < :requestedEnd
          AND b.endTime > :requestedStart
    """)
    Set<UUID> findBusyUserIds(
        @Param("userIds") List<UUID> userIds,
        @Param("requestedStart") Instant requestedStart,
        @Param("requestedEnd") Instant requestedEnd
    );

    @Query("""
        SELECT b FROM AvailabilityBlock b
        WHERE b.userId IN :userIds AND b.startTime < :end AND b.endTime > :start
    """)
    List<AvailabilityBlock> findMonthlyBlocks(@Param("userIds") List<UUID> userIds,
        @Param("start") Instant start, @Param("end") Instant end);

    Optional<AvailabilityBlock> findBySourceTypeAndSourceIdAndUserId(
        AvailabilitySourceType sourceType, String sourceId, UUID userId
    );

    List<AvailabilityBlock> findBySourceTypeAndSourceId(
        AvailabilitySourceType sourceType, String sourceId
    );

    @Modifying
    void deleteBySourceTypeAndSourceIdAndUserId(
        AvailabilitySourceType sourceType, String sourceId, UUID userId
    );

    @Modifying
    void deleteBySourceTypeAndSourceId(
        AvailabilitySourceType sourceType, String sourceId
    );
}
