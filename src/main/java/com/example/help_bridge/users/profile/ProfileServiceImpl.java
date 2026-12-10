package com.example.help_bridge.users.profile;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.common.cache.CacheNames;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.accounttoken.service.AccountTokenService;
import com.example.help_bridge.users.auth.AccountEmailPolicy;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.systemadmin.repository.SystemAdminRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Transactional
public class ProfileServiceImpl implements ProfileService {

    private static final String ACCOUNT_NOT_FOUND_MESSAGE = "Account not found";

    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final SystemAdminRepository admins;
    private final PasswordEncoder passwordEncoder;
    private final AccountEmailPolicy emailPolicy;
    private final AccountTokenService accountTokens;

    @Override
    @Transactional(readOnly = true)
    public Profile current() {
        Account account = account();
        return new Profile(account.type, account.firstName, account.lastName, account.email, account.phone,
                account.phoneSetter != null, account.emailChangeable());
    }

    @Override
    @AuditAction("PROFILE_UPDATED")
    @CacheEvict(cacheNames = {CacheNames.FUND_REPORTS, CacheNames.VOLUNTEER_REPORTS}, allEntries = true)
    public void updateDetails(String firstName, String lastName, String phone) {
        Account account = account();
        account.nameSetter.accept(new String[]{firstName.trim(), lastName.trim()});
        if (account.phoneSetter != null && phone != null && !phone.isBlank()) {
            if (account.type == AccountType.VOLUNTEER) {
                var volunteer = volunteers.findByEmail(account.email).orElseThrow();
                volunteers.findByFundIdAndPhone(volunteer.getFund().getId(), phone.trim())
                        .filter(other -> !other.getId().equals(volunteer.getId()))
                        .ifPresent(other -> { throw new PhoneAlreadyUsedException(); });
            }
            account.phoneSetter.accept(phone.trim());
        }
    }

    @Override
    @AuditAction("PASSWORD_CHANGED")
    public void changePassword(String currentPassword, String newPassword) {
        Account account = account();
        if (!passwordEncoder.matches(currentPassword, account.passwordHash)) {
            throw new WrongPasswordException();
        }
        account.passwordSetter.accept(passwordEncoder.encode(newPassword));
    }

    @Override
    @AuditAction("EMAIL_CHANGED")
    public void changeEmail(String currentPassword, String newEmail) {
        Account account = account();
        if (!account.emailChangeable()) {
            throw new AccessDeniedException("The e-mail of this account type is changed by an administrator");
        }
        if (!passwordEncoder.matches(currentPassword, account.passwordHash)) {
            throw new WrongPasswordException();
        }
        String email = newEmail.trim().toLowerCase(Locale.ROOT);
        if (email.equalsIgnoreCase(account.email)) {
            return;
        }
        if (emailPolicy.isTakenByAnother(email, account.type, account.id)) {
            throw new EmailAlreadyUsedException();
        }
        account.emailSetter.accept(email);
        accountTokens.sendEmailVerification(account.type, email);
    }

    private Account account() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || !auth.getName().contains(":")) {
            throw new AccessDeniedException("Sign in to manage your profile");
        }
        String name = auth.getName();
        AccountType type = AccountType.fromString(name.substring(0, name.indexOf(':')));
        String email = name.substring(name.indexOf(':') + 1);
        return switch (type) {
            case APPLICANT -> users.findByEmailIgnoreCase(email).map(u -> new Account(type, u.getId(), u.getEmail(),
                    u.getFirstName(), u.getLastName(), u.getPhone(), u.getPasswordHash(),
                    n -> { u.setFirstName(n[0]); u.setLastName(n[1]); }, u::setPhone,
                    u::setPasswordHash, e -> { u.setEmail(e); u.setEmailVerified(false); })).orElseThrow(() -> new AccessDeniedException(ACCOUNT_NOT_FOUND_MESSAGE));
            case FUND_REPRESENTATIVE -> representatives.findByEmailIgnoreCase(email).map(r -> new Account(type, r.getId(),
                    r.getEmail(), r.getFirstName(), r.getLastName(), r.getPhone(), r.getPasswordHash(),
                    n -> { r.setFirstName(n[0]); r.setLastName(n[1]); }, r::setPhone,
                    r::setPasswordHash, e -> { r.setEmail(e); r.setEmailVerified(false); })).orElseThrow(() -> new AccessDeniedException(ACCOUNT_NOT_FOUND_MESSAGE));
            case VOLUNTEER -> volunteers.findByEmail(email.toLowerCase(Locale.ROOT)).map(v -> new Account(type, v.getId(),
                    v.getEmail(), v.getFirstName(), v.getLastName(), v.getPhone(), v.getPasswordHash(),
                    n -> { v.setFirstName(n[0]); v.setLastName(n[1]); }, v::setPhone,
                    v::setPasswordHash, null)).orElseThrow(() -> new AccessDeniedException(ACCOUNT_NOT_FOUND_MESSAGE));
            case SYSTEM_ADMIN -> admins.findByEmailIgnoreCase(email).map(a -> new Account(type, a.getId(),
                    a.getEmail(), a.getFirstName(), a.getLastName(), null, a.getPasswordHash(),
                    n -> { a.setFirstName(n[0]); a.setLastName(n[1]); }, null,
                    a::setPasswordHash, null)).orElseThrow(() -> new AccessDeniedException(ACCOUNT_NOT_FOUND_MESSAGE));
        };
    }

    private record Account(AccountType type, Long id, String email, String firstName, String lastName, String phone,
                           String passwordHash, Consumer<String[]> nameSetter, Consumer<String> phoneSetter,
                           Consumer<String> passwordSetter, Consumer<String> emailSetter) {
        boolean emailChangeable() {
            return emailSetter != null;
        }
    }
}
