package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;

public interface FundReportService {

    /** Both ends of the period are inclusive. Representatives may only read their own fund; admins any fund. */
    FundReportResponse getReport(Long fundId, VolunteerStatisticsRequest period);

    /** The same period for a single volunteer of the fund (removed volunteers included). */
    VolunteerReportResponse getVolunteerReport(Long fundId, Long volunteerId, VolunteerStatisticsRequest period);
}
