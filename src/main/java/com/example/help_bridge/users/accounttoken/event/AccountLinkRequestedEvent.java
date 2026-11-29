package com.example.help_bridge.users.accounttoken.event;

/** A one-time link must be e-mailed to the account owner (e-mail confirmation or password reset). */
public record AccountLinkRequestedEvent(String email, String name, AccountTokenPurpose purpose, String link) {
    @Override
    public String toString() {
        return "AccountLinkRequestedEvent[email=" + email + ", purpose=" + purpose + ", link=****]";
    }
}
