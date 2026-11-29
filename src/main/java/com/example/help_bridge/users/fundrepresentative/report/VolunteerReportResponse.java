package com.example.help_bridge.users.fundrepresentative.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** What one volunteer closed for the fund in a period. */
public record VolunteerReportResponse(Long volunteerId, String name, boolean active, LocalDate from, LocalDate to,
                                      long closedFundraisersCount, List<ClosedFundraiser> closed) {

    public record ClosedFundraiser(Long fundraiserId, Long requestId, String institution, BigDecimal amount,
                                   LocalDateTime closedAt) {}
}
