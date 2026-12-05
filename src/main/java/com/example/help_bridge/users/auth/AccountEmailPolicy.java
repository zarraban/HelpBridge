package com.example.help_bridge.users.auth;

import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.systemadmin.repository.SystemAdminRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AccountEmailPolicy {

    private static final long NO_ACCOUNT = -1L;

    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final SystemAdminRepository admins;

    public boolean isTakenByAnother(String email, AccountType ownType, Long ownId) {
        String address = email.trim();
        return users.existsByEmailIgnoreCaseAndIdNot(address, idFor(AccountType.APPLICANT, ownType, ownId))
                || representatives.existsByEmailIgnoreCaseAndIdNot(address, idFor(AccountType.FUND_REPRESENTATIVE, ownType, ownId))
                || volunteers.existsByEmailIgnoreCaseAndIdNot(address, idFor(AccountType.VOLUNTEER, ownType, ownId))
                || admins.existsByEmailIgnoreCaseAndIdNot(address, idFor(AccountType.SYSTEM_ADMIN, ownType, ownId));
    }

    public boolean isTaken(String email) {
        return isTakenByAnother(email, null, null);
    }

    private static long idFor(AccountType repositoryType, AccountType ownType, Long ownId) {
        return repositoryType == ownType && ownId != null ? ownId : NO_ACCOUNT;
    }
}
