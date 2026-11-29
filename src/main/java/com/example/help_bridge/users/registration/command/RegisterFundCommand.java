package com.example.help_bridge.users.registration.command;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record RegisterFundCommand(String firstName, String lastName, @JsonIgnore String password,
                                  String fundName, String edrpou, @JsonIgnore String iban,
                                  String registeredAddress, String actualAddress, String email,
                                  String phone, String website, String socialMediaLinks) {
    @Override
    public String toString() {
        return "RegisterFundCommand[firstName=" + firstName + ", lastName=" + lastName + ", password=****"
                + ", fundName=" + fundName + ", edrpou=" + edrpou + ", email=" + email + ", phone=" + phone + "]";
    }
}
