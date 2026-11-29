package com.example.help_bridge.fundraising.fundraiser.web;

import com.example.help_bridge.fundraising.fundraiser.dto.request.AddEvidenceRequest;
import jakarta.validation.constraints.Size;

public record EvidenceForm(
        @Size(min = 5, max = 50, message = "Номер квитанції має містити від 5 до 50 символів") String receiptNumber,
        @Size(max = 1000, message = "Відгук має містити до 1000 символів") String recipientFeedback,
        @Size(max = 500, message = "Посилання має містити до 500 символів") String attachmentUrl,
        @Size(max = 200, message = "Назва звіту має містити до 200 символів") String reportTitle,
        @Size(max = 1000, message = "Опис звіту має містити до 1000 символів") String reportDescription,
        @Size(max = 500, message = "Посилання на звіт має містити до 500 символів") String reportUrl
) {
    public EvidenceForm {
        receiptNumber = normalize(receiptNumber);
        recipientFeedback = normalize(recipientFeedback);
        attachmentUrl = normalize(attachmentUrl);
        reportTitle = normalize(reportTitle);
        reportDescription = normalize(reportDescription);
        reportUrl = normalize(reportUrl);
    }

    public EvidenceForm(String receiptNumber, String recipientFeedback, String attachmentUrl) {
        this(receiptNumber, recipientFeedback, attachmentUrl, null, null, null);
    }

    public boolean isEmpty() {
        return receiptNumber == null && recipientFeedback == null && attachmentUrl == null
                && reportTitle == null && reportDescription == null && reportUrl == null;
    }

    /** Anything about a report is given, so the report must be named. */
    public boolean hasReportDetailsWithoutTitle() {
        return reportTitle == null && (reportDescription != null || reportUrl != null);
    }

    public AddEvidenceRequest toRequest() {
        return new AddEvidenceRequest(receiptNumber, recipientFeedback, attachmentUrl,
                reportTitle, reportDescription, reportUrl);
    }

    private static String normalize(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
