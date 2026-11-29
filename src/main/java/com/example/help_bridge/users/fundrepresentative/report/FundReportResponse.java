package com.example.help_bridge.users.fundrepresentative.report;

import java.time.LocalDate;
import java.util.List;

/** Fund report for a period: closed fundraisers and the volunteer ranking by closed fundraisers. */
public record FundReportResponse(Long fundId, String fundName, LocalDate from, LocalDate to,
                                 long closedFundraisersCount, List<VolunteerRank> ranking) {

    public record VolunteerRank(int place, Long volunteerId, String name, long closedFundraisersCount, boolean active) {}
}
