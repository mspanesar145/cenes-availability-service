package com.cenes.availability.service;

import com.cenes.availability.dto.AvailabilityCheckRequest;
import com.cenes.availability.dto.AvailabilityCheckResponse;
import com.cenes.availability.dto.MemberAvailabilityResponse;
import com.cenes.availability.enums.MemberAvailabilityStatus;
import com.cenes.availability.repository.AvailabilityBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import com.cenes.availability.dto.MonthlyAvailabilityRequest;
import com.cenes.availability.dto.MonthlyAvailabilityResponse;
import com.cenes.availability.enums.AvailabilitySourceType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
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

        return summarize(memberIds, busyIds);
    }

    @Transactional(readOnly = true)
    public MonthlyAvailabilityResponse monthly(MonthlyAvailabilityRequest r) {
        if (!r.endTime().isAfter(r.startTime())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End time must be after start time");
        final ZoneId zone;
        try { zone = ZoneId.of(r.timezone()); } catch (DateTimeException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid timezone"); }
        var ids = r.memberIds().stream().distinct().toList();
        var month = r.month();
        var blocks = repository.findMonthlyBlocks(ids, month.atDay(1).atStartOfDay(zone).toInstant(), month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant());
        var days = new ArrayList<MonthlyAvailabilityResponse.Day>();
        for (int i=1; i<=month.lengthOfMonth(); i++) {
            var date = month.atDay(i);
            var start = date.atTime(r.startTime()).atZone(zone).toInstant();
            var end = date.atTime(r.endTime()).atZone(zone).toInstant();
            if (!end.isAfter(start)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid interval due to timezone transition");
            Set<UUID> busy = new HashSet<>();
            for (var b : blocks) {
                if (r.excludeEventId()!=null && b.getSourceType()==AvailabilitySourceType.INTERNAL_EVENT && r.excludeEventId().toString().equals(b.getSourceId())) continue;
                if (b.getStartTime().isBefore(end) && b.getEndTime().isAfter(start)) busy.add(b.getUserId());
            }
            days.add(new MonthlyAvailabilityResponse.Day(date,start,end,summarize(ids,busy)));
        }
        return new MonthlyAvailabilityResponse(month,days);
    }

    private AvailabilityCheckResponse summarize(List<UUID> memberIds, Set<UUID> busyIds) {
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
