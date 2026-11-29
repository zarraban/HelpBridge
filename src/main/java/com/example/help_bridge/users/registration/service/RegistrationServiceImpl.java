package com.example.help_bridge.users.registration.service;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.exception.DuplicateFundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.accounttoken.service.AccountTokenService;
import com.example.help_bridge.users.auth.AccountEmailPolicy;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.registration.command.RegisterApplicantCommand;
import com.example.help_bridge.users.registration.command.RegisterFundCommand;
import com.example.help_bridge.users.registration.exception.DuplicateEmailException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl implements RegistrationService {

    private final UserRepository users;
    private final AccountEmailPolicy emailPolicy;
    private final FundRepository funds;
    private final FundRepresentativeRepository representatives;
    private final PasswordEncoder passwordEncoder;
    private final AccountTokenService accountTokens;

    @Override
    @Transactional
    @AuditAction("APPLICANT_REGISTERED")
    public void registerApplicant(RegisterApplicantCommand command) {
        String email = normalize(command.email());
        requireEmailFree(email);
        User applicant = new User(command.firstName().trim(), command.lastName().trim(), email,
                command.phone().trim(), passwordEncoder.encode(command.password()));
        applicant.setEmailVerified(false);
        users.save(applicant);
        accountTokens.sendEmailVerification(AccountType.APPLICANT, email);
    }

    @Override
    @Transactional
    @AuditAction("FUND_REGISTERED")
    public void registerFund(RegisterFundCommand command) {
        String email = normalize(command.email());
        requireEmailFree(email);
        String edrpou = command.edrpou().trim();
        if (funds.existsByEdrpou(edrpou)) {
            throw new DuplicateFundException(edrpou);
        }
        String phone = command.phone().trim();
        // New funds always start as PENDING_APPROVAL (Fund default) and cannot see the pool until approved.
        Fund fund = new Fund(command.fundName().trim(), edrpou, command.iban().trim(),
                command.registeredAddress().trim(), command.actualAddress().trim(), phone, email,
                command.website().trim(), SocialLinksParser.parse(command.socialMediaLinks()));
        FundRepresentative representative = new FundRepresentative(command.firstName().trim(), command.lastName().trim(),
                email, phone, passwordEncoder.encode(command.password()), fund);
        representative.setEmailVerified(false);
        funds.save(fund);
        representatives.save(representative);
        accountTokens.sendEmailVerification(AccountType.FUND_REPRESENTATIVE, email);
    }

    private void requireEmailFree(String email) {
        if (emailPolicy.isTaken(email)) {
            throw new DuplicateEmailException();
        }
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
