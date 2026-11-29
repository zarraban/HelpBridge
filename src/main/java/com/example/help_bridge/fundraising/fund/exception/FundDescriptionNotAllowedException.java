package com.example.help_bridge.fundraising.fund.exception;

public class FundDescriptionNotAllowedException extends RuntimeException {
    public FundDescriptionNotAllowedException(Long id) {
        super("Fund with id " + id + " is not approved yet, description can not be changed");
    }
}