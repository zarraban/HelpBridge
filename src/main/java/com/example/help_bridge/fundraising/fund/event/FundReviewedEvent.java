package com.example.help_bridge.fundraising.fund.event;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;

import java.util.List;

public record FundReviewedEvent(Long fundId, String fundName, List<String> recipientEmails,
                                FundStatus decision, String comment) {}
