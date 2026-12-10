package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FundReportServiceImpl implements FundReportService {

    private final VolunteerAccessPolicy access;
    private final FundReportCalculator calculator;

    @Override
    public FundReportResponse getReport(Long fundId, VolunteerStatisticsRequest period) {
        access.requireViewFund(fundId);
        return calculator.calculateFundReport(fundId, period);
    }

    @Override
    public VolunteerReportResponse getVolunteerReport(Long fundId, Long volunteerId, VolunteerStatisticsRequest period) {
        access.requireViewFund(fundId);
        return calculator.calculateVolunteerReport(fundId, volunteerId, period);
    }
}
