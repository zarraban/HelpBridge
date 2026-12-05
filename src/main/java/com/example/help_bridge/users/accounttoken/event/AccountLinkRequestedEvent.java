package com.example.help_bridge.users.accounttoken.event;

public record AccountLinkRequestedEvent(String email, String name, AccountTokenPurpose purpose, String link) {
    @Override
    public String toString() {
        return "AccountLinkRequestedEvent[email=" + email + ", purpose=" + purpose + ", link=****]";
    }
}
