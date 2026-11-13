package com.cenes.availability.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AvailabilityCheckRequest(
    @NotNull Instant startTime,
    @NotNull Instant endTime,
    @NotEmpty @Size(max = 500) List<@NotNull UUID> memberIds
) {}
