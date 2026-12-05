package com.example.help_bridge.users.registration.service;

import com.example.help_bridge.users.registration.command.RegisterApplicantCommand;
import com.example.help_bridge.users.registration.command.RegisterFundCommand;

public interface RegistrationService {

    void registerApplicant(RegisterApplicantCommand command);

    void registerFund(RegisterFundCommand command);
}
