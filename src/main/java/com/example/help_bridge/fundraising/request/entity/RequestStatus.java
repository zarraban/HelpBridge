package com.example.help_bridge.fundraising.request.entity;

public enum RequestStatus {
    PENDING_VERIFICATION,
    NEW,
    IN_PROGRESS,
    CLOSED,
    REJECTED;

    public boolean canTransitionTo(RequestStatus next) {
        return switch (this) {
            case PENDING_VERIFICATION -> next == NEW || next == REJECTED;
            case NEW -> next == IN_PROGRESS;
            case IN_PROGRESS -> next == CLOSED || next == NEW;
            case CLOSED, REJECTED -> false;
        };
    }
}