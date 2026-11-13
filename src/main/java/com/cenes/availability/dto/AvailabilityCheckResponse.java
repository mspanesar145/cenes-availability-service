package com.cenes.availability.dto;

import java.util.List;

public record AvailabilityCheckResponse(
    int totalMembers,
    int availableMembers,
    int busyMembers,
    double actualAvailabilityPercentage,
    int availabilityPercentage,
    String colorCode,
    String colorName,
    List<MemberAvailabilityResponse> members
) {}
