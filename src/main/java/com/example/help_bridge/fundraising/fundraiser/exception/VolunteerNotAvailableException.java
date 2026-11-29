package com.example.help_bridge.fundraising.fundraiser.exception;

/** The volunteer does not exist, was removed or is not active, so cannot be assigned. */
public class VolunteerNotAvailableException extends RuntimeException {
    public VolunteerNotAvailableException(String message) {
        super(message);
    }
}
