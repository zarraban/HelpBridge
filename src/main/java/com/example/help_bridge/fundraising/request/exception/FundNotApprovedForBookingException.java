package com.example.help_bridge.fundraising.request.exception;

public class FundNotApprovedForBookingException extends RuntimeException {
    public FundNotApprovedForBookingException(Long fundId) {
        super("Fund with ID " + fundId + " does not have APPROVED status and cannot book requests");
    }
}