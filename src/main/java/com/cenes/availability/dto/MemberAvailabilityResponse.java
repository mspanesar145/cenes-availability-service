package com.cenes.availability.dto;

import com.cenes.availability.enums.MemberAvailabilityStatus;
import java.util.UUID;

public record MemberAvailabilityResponse(
    UUID userId,
    MemberAvailabilityStatus status
) {}
