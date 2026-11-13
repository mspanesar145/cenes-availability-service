package com.cenes.availability.controller;

import com.cenes.availability.dto.AvailabilityCheckRequest;
import com.cenes.availability.dto.AvailabilityCheckResponse;
import com.cenes.availability.service.AvailabilityService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/availability")
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    public AvailabilityController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @PostMapping("/check")
    public AvailabilityCheckResponse check(@Valid @RequestBody AvailabilityCheckRequest request) {
        return availabilityService.checkAvailability(request);
    }
}
