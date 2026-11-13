package com.cenes.availability.entity;

import com.cenes.availability.enums.AvailabilitySourceType;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "availability_blocks",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_availability_source_user",
        columnNames = {"source_type", "source_id", "user_id"}
    ),
    indexes = @Index(
        name = "idx_availability_user_start_end",
        columnList = "user_id, start_time, end_time"
    )
)
public class AvailabilityBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private AvailabilitySourceType sourceType;

    @Column(name = "source_id", nullable = false, length = 255)
    private String sourceId;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected AvailabilityBlock() {}

    public AvailabilityBlock(UUID userId, AvailabilitySourceType sourceType,
                             String sourceId, Instant startTime, Instant endTime) {
        this.userId = userId;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        updateTime(startTime, endTime);
    }

    public void updateTime(Instant startTime, Instant endTime) {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("End time must be after start time");
        }
        this.startTime = startTime;
        this.endTime = endTime;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public AvailabilitySourceType getSourceType() { return sourceType; }
    public String getSourceId() { return sourceId; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
}
