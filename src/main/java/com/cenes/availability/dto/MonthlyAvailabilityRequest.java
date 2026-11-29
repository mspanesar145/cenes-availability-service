package com.cenes.availability.dto;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
public record MonthlyAvailabilityRequest(@NotNull YearMonth month, @NotNull LocalTime startTime,
 @NotNull LocalTime endTime, @NotBlank String timezone,
 @NotEmpty @Size(max=500) List<@NotNull UUID> memberIds, UUID excludeEventId) {}
