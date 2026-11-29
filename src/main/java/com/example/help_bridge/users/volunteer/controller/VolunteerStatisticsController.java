package com.example.help_bridge.users.volunteer.controller;

import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.dto.response.VolunteerStatisticsResponse;
import com.example.help_bridge.users.volunteer.service.VolunteerStatisticsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@org.springframework.security.access.prepost.PreAuthorize("@volunteerAccessPolicy.canReadVolunteer(#volunteerId)")
@RequestMapping("/api/volunteers/{volunteerId}/statistics")
public class VolunteerStatisticsController {

    private final VolunteerStatisticsService service;

    public VolunteerStatisticsController(VolunteerStatisticsService service) {
        this.service = service;
    }

    //GET /api/volunteers/{volunteerId}/statistics?from=2026-01-01&to=2026-09-14
    @GetMapping
    public ResponseEntity<VolunteerStatisticsResponse> getClosedFundraisersStatistics(
            @PathVariable Long volunteerId,
            @Valid @ModelAttribute VolunteerStatisticsRequest period
    ) {
        return ResponseEntity.ok(service.getClosedFundraisersStatistics(volunteerId, period));
    }
}
