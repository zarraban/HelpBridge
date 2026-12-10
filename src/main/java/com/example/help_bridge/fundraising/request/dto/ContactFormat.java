package com.example.help_bridge.fundraising.request.dto;

public final class ContactFormat {

    public static final String PHONE_OR_EMAIL =
            "^(\\+?[0-9][0-9 ()\\-]{5,18}[0-9]|[^@\\s]++@(?:[^@\\s.]++\\.)++[^@\\s.]{2,}+)$";

    private ContactFormat() {
    }
}
