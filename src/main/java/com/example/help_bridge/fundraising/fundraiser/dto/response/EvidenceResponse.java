package com.example.help_bridge.fundraising.fundraiser.dto.response;

import java.time.LocalDateTime;

public record EvidenceResponse(
        Long evidenceId,
        Long fundraiserId,
        String receiptNumber,
        String recipientFeedback,
        String attachmentUrl,
        LocalDateTime createdAt,
        String reportTitle,
        String reportDescription,
        String reportUrl
) {
    public EvidenceResponse(Long evidenceId, Long fundraiserId, String receiptNumber, String recipientFeedback,
                            String attachmentUrl, LocalDateTime createdAt) {
        this(evidenceId, fundraiserId, receiptNumber, recipientFeedback, attachmentUrl, createdAt, null, null, null);
    }
}
