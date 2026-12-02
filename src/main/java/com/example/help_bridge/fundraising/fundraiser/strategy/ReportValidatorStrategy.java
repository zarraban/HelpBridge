package com.example.help_bridge.fundraising.fundraiser.strategy;

import com.example.help_bridge.fundraising.fundraiser.entity.Evidence;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidEvidenceException;
import org.springframework.stereotype.Component;

@Component
public class ReportValidatorStrategy implements EvidenceValidatorStrategy {

    @Override
    public boolean supports(Evidence evidence) {
        return present(evidence.getReportTitle()) || present(evidence.getReportDescription())
                || present(evidence.getReportUrl());
    }

    @Override
    public void validate(Evidence evidence) {
        if (!present(evidence.getReportTitle())) {
            throw new InvalidEvidenceException("A report needs a title: say what the report is");
        }
        String url = evidence.getReportUrl();
        if (present(url) && !url.startsWith("http://") && !url.startsWith("https://")) {
            throw new InvalidEvidenceException("The link to the report should start from http:// or https://!");
        }
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }
}
