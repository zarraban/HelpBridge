package com.example.help_bridge.fundraising.fund.event;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;

import java.util.List;

/** An admin approved or rejected a fund; carries who to tell and the admin's free-text explanation. */
public record FundReviewedEvent(Long fundId, String fundName, List<String> recipientEmails,
                                FundStatus decision, String comment) {}
