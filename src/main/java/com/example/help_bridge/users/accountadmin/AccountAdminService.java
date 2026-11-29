package com.example.help_bridge.users.accountadmin;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;

/**
 * Moderation of other people's accounts by an administrator: finding them, blocking and unblocking,
 * and deleting applicants who never submitted a request. Volunteers are added, edited and removed by the
 * representatives of their own fund; the administrator can only block them.
 */
@Service
@RequiredArgsConstructor
public class AccountAdminService {

    static final int LIMIT = 200;

    public record AccountRow(AccountType type, Long id, String name, String email, String phone, String fundName,
                             boolean blocked, boolean emailVerified, boolean active) {}

    public static class ApplicantHasRequestsException extends RuntimeException {
        public ApplicantHasRequestsException() {
            super("The applicant has requests, so the account cannot be deleted; block it instead");
        }
    }

    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final RequestRepository requests;

    @Transactional(readOnly = true)
    public List<AccountRow> search(AccountType type, String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<AccountRow> rows = switch (type) {
            case APPLICANT -> users.findAll().stream().map(u -> new AccountRow(type, u.getId(),
                    u.getFirstName() + " " + u.getLastName(), u.getEmail(), u.getPhone(), null,
                    u.isBlocked(), u.isEmailVerified(), true)).toList();
            case FUND_REPRESENTATIVE -> representatives.findAllWithFund().stream().map(r -> new AccountRow(type, r.getId(),
                    r.getFirstName() + " " + r.getLastName(), r.getEmail(), r.getPhone(), r.getFund().getFundName(),
                    r.isBlocked(), r.isEmailVerified(), true)).toList();
            case VOLUNTEER -> volunteers.findAll().stream().map(v -> new AccountRow(type, v.getId(),
                    v.getFirstName() + " " + v.getLastName(), v.getEmail(), v.getPhone(), v.getFund().getFundName(),
                    v.isBlocked(), true, v.isActive())).toList();
            case SYSTEM_ADMIN -> List.of();
        };
        return rows.stream()
                .filter(r -> needle.isEmpty() || r.name().toLowerCase(Locale.ROOT).contains(needle)
                        || r.email().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(AccountRow::name, String.CASE_INSENSITIVE_ORDER))
                .limit(LIMIT).toList();
    }

    @Transactional
    @AuditAction("ACCOUNT_BLOCK_CHANGED")
    public void setBlocked(AccountType type, Long id, boolean blocked) {
        switch (type) {
            case APPLICANT -> users.findById(id).orElseThrow(NoSuchElementException::new).setBlocked(blocked);
            case FUND_REPRESENTATIVE -> representatives.findById(id).orElseThrow(NoSuchElementException::new).setBlocked(blocked);
            case VOLUNTEER -> volunteers.findById(id).orElseThrow(NoSuchElementException::new).setBlocked(blocked);
            case SYSTEM_ADMIN -> throw new IllegalArgumentException("Administrators cannot be blocked here");
        }
    }

    @Transactional(readOnly = true)
    public AccountRow find(AccountType type, Long id) {
        return search(type, "").stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(NoSuchElementException::new);
    }

    @Transactional
    @AuditAction("APPLICANT_DELETED")
    public void deleteApplicant(Long id) {
        var applicant = users.findById(id).orElseThrow(NoSuchElementException::new);
        if (requests.existsByRequesterId(id)) {
            throw new ApplicantHasRequestsException();
        }
        users.delete(applicant);
    }
}
