package com.example.help_bridge.fundraising.request.event;

/** A fund gave a booked request back to the shared pool. */
public record RequestReleasedEvent(Long requestId, Long fundId) {}
