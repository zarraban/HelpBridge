package com.example.help_bridge.fundraising.fundraiser.entity;

public enum FundraiserStatus {
    PENDING_ASSIGNMENT,
    IN_PROGRESS,
    CLOSED,
    /** The fund gave the request back to the pool before any evidence was attached. */
    CANCELLED
}
