package com.example.help_bridge.fundraising.fundraiser.event;

/** Published when a fundraiser is closed, so the request it was raised for can be closed too. */
public record FundraiserClosedEvent(Long fundraiserId, Long requestId) {}
