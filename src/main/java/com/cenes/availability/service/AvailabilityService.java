package com.cenes.availability.service;

import com.cenes.availability.dto.AvailabilityCheckRequest;
import com.cenes.availability.dto.AvailabilityCheckResponse;
import com.cenes.availability.dto.MemberAvailabilityResponse;
import com.cenes.availability.enums.MemberAvailabilityStatus;
import com.cenes.availability.repository.AvailabilityBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AvailabilityService {

    private final AvailabilityBlockRepository repository;

    public AvailabilityService(AvailabilityBlockRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public AvailabilityCheckResponse checkAvailability(AvailabilityCheckRequest request) {
        Instant start = request.startTime();
        Instant end = request.endTime();

        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        List<UUID> memberIds = request.memberIds().stream().distinct().toList();
        if (memberIds.isEmpty()) {
            throw new IllegalArgumentException("At least one member is required");
        }

        Set<UUID> busyIds = repository.findBusyUserIds(memberIds, start, end);

        List<MemberAvailabilityResponse> statuses = memberIds.stream()
            .map(id -> new MemberAvailabilityResponse(
                id,
                busyIds.contains(id)
                    ? MemberAvailabilityStatus.BUSY
                    : MemberAvailabilityStatus.AVAILABLE
            ))
            .toList();

        int total = statuses.size();
        int busy = busyIds.size();
        int available = total - busy;
        double actual = available * 100.0 / total;
        Band band = Band.from(actual);

        return new AvailabilityCheckResponse(
            total, available, busy, actual,
            band.percentage, band.colorCode, band.colorName, statuses
        );
    }

    private enum Band {
        ZERO(0, "#FF0000", "Red"),
        TWENTY_FIVE(25, "#FFFF00", "Yellow"),
        FIFTY(50, "#FFA500", "Orange"),
        SEVENTY_FIVE(75, "#39FF14", "Neon"),
        ONE_HUNDRED(100, "#008000", "Green");

        private final int percentage;
        private final String colorCode;
        private final String colorName;

        Band(int percentage, String colorCode, String colorName) {
            this.percentage = percentage;
            this.colorCode = colorCode;
            this.colorName = colorName;
        }

        static Band from(double value) {
            if (value >= 100) return ONE_HUNDRED;
            if (value >= 75) return SEVENTY_FIVE;
            if (value >= 50) return FIFTY;
            if (value >= 25) return TWENTY_FIVE;
            return ZERO;
        }
    }
}
