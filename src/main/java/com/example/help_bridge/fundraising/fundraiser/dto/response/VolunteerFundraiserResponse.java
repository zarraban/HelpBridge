package com.example.help_bridge.fundraising.fundraiser.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VolunteerFundraiserResponse(
        FundraiserResponse fundraiser,
        RequestSummary request,
        List<FundraiserAssignmentResponse> assignments
) {
    public record RequestSummary(String assistanceType, BigDecimal amount, LocalDate deadline,
                                 String institutionName, String needDescription,
                                 String institutionContact, String additionalInfo,
                                 String applicantName, String applicantPhone, String applicantEmail,
                                 String situationDescription, String applicationNumber,
                                 List<DocumentLink> documents) {
        public RequestSummary(String assistanceType, BigDecimal amount, LocalDate deadline,
                              String institutionName, String needDescription) {
            this(assistanceType, amount, deadline, institutionName, needDescription,
                    null, null, null, null, null, null, null, List.of());
        }
    }

    public record DocumentLink(String name, String url) {}
}
