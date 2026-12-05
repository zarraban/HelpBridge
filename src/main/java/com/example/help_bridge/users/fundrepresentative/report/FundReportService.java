package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;

public interface FundReportService {

    FundReportResponse getReport(Long fundId, VolunteerStatisticsRequest period);

    VolunteerReportResponse getVolunteerReport(Long fundId, Long volunteerId, VolunteerStatisticsRequest period);
}
