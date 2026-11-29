package com.example.help_bridge.users.registration.command;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record RegisterApplicantCommand(String firstName, String lastName, String email, String phone,
                                       @JsonIgnore String password) {
    @Override
    public String toString() {
        return "RegisterApplicantCommand[firstName=" + firstName + ", lastName=" + lastName
                + ", email=" + email + ", phone=" + phone + ", password=****]";
    }
}
