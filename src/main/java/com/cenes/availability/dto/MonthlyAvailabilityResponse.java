package com.cenes.availability.dto;
import java.time.*;
import java.util.*;
public record MonthlyAvailabilityResponse(YearMonth month, List<Day> days) {
 public record Day(LocalDate date, Instant startTime, Instant endTime, AvailabilityCheckResponse availability) {}
}
