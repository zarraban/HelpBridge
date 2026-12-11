package com.example.help_bridge.users.volunteer.service;

import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.dto.response.VolunteerStatisticsResponse;

import java.math.BigDecimal;

public interface VolunteerStatisticsService {
    VolunteerStatisticsResponse getClosedFundraisersStatistics(Long volunteerId, VolunteerStatisticsRequest period);

    default VolunteerSummaryStatistics getSummaryStatistics(Long volunteerId, VolunteerStatisticsRequest period) {
        long closed = getClosedFundraisersStatistics(volunteerId, period).closedFundraisersCount();
        return new VolunteerSummaryStatistics(0, closed, 0, 0, BigDecimal.ZERO);
    }

    record VolunteerSummaryStatistics(
            long activeCount,
            long closedCount,
            long returnedCount,
            long evidencesCount,
            BigDecimal closedTotalAmount
    ) {}
}
