package com.example.help_bridge.users.fundrepresentative.report;

import java.time.LocalDate;
import java.util.List;

public record FundReportResponse(Long fundId, String fundName, LocalDate from, LocalDate to,
                                 long closedFundraisersCount, List<VolunteerRank> ranking) {

    public record VolunteerRank(int place, Long volunteerId, String name, long closedFundraisersCount, boolean active) {}
}
