package com.example.help_bridge.users.registration.service;

import com.example.help_bridge.users.registration.command.RegisterApplicantCommand;
import com.example.help_bridge.users.registration.command.RegisterFundCommand;

public interface RegistrationService {

    /** Creates an APPLICANT account. Email must be unique across all account types. */
    void registerApplicant(RegisterApplicantCommand command);

    /**
     * Creates a fund in PENDING_APPROVAL together with its first representative.
     * The fund gets no access to the shared request pool until an admin approves it.
     */
    void registerFund(RegisterFundCommand command);
}
