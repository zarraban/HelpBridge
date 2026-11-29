package com.example.help_bridge.users.fundrepresentative.service;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.users.accounttoken.service.AccountTokenService;
import com.example.help_bridge.users.auth.AccountEmailPolicy;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.exception.DuplicateFundRepresentativeException;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** A representative adds a colleague to their own fund; the colleague must confirm the e-mail before logging in. */
@Service
@RequiredArgsConstructor
public class FundColleagueService {

    public record NewColleague(String firstName, String lastName, String email, String phone, String password) {
        @Override
        public String toString() {
            return "NewColleague[firstName=" + firstName + ", lastName=" + lastName + ", email=" + email + ", password=****]";
        }
    }

    private final FundRepresentativeRepository representatives;
    private final FundRepository funds;
    private final AccountEmailPolicy emailPolicy;
    private final PasswordEncoder passwordEncoder;
    private final AccountTokenService accountTokens;

    @Transactional(readOnly = true)
    public List<FundRepresentative> colleaguesOf(Long fundId) {
        return representatives.findByFundIdWithFund(fundId);
    }

    @Transactional
    @AuditAction("FUND_COLLEAGUE_ADDED")
    public void addColleague(Long fundId, NewColleague colleague) {
        String email = colleague.email().trim().toLowerCase(Locale.ROOT);
        if (emailPolicy.isTaken(email)) {
            throw new DuplicateFundRepresentativeException(email);
        }
        var fund = funds.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));
        var representative = new FundRepresentative(colleague.firstName().trim(), colleague.lastName().trim(), email,
                colleague.phone().trim(), passwordEncoder.encode(colleague.password()), fund);
        representative.setEmailVerified(false);
        representatives.save(representative);
        accountTokens.sendEmailVerification(AccountType.FUND_REPRESENTATIVE, email);
    }
}
