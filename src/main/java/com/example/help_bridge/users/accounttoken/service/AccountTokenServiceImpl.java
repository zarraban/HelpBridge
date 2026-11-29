package com.example.help_bridge.users.accounttoken.service;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.accounttoken.entity.AccountToken;
import com.example.help_bridge.users.accounttoken.event.AccountLinkRequestedEvent;
import com.example.help_bridge.users.accounttoken.event.AccountTokenPurpose;
import com.example.help_bridge.users.accounttoken.exception.InvalidAccountTokenException;
import com.example.help_bridge.users.accounttoken.repository.AccountTokenRepository;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.systemadmin.repository.SystemAdminRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional
public class AccountTokenServiceImpl implements AccountTokenService {

    static final Duration VERIFICATION_TTL = Duration.ofHours(24);
    static final Duration RESET_TTL = Duration.ofMinutes(30);
    static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);

    private final SecureRandom random = new SecureRandom();
    private final AccountTokenRepository tokens;
    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final SystemAdminRepository admins;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final String baseUrl;

    public AccountTokenServiceImpl(AccountTokenRepository tokens, UserRepository users,
                                   FundRepresentativeRepository representatives, VolunteerRepository volunteers,
                                   SystemAdminRepository admins, PasswordEncoder passwordEncoder,
                                   ApplicationEventPublisher events,
                                   @Value("${helpbridge.public-base-url:http://localhost:8080}") String baseUrl) {
        this.tokens = tokens;
        this.users = users;
        this.representatives = representatives;
        this.volunteers = volunteers;
        this.admins = admins;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public void sendEmailVerification(AccountType accountType, String email) {
        String normalized = normalize(email);
        findAccount(accountType, normalized).ifPresent(account -> issue(account, AccountTokenPurpose.EMAIL_VERIFICATION));
    }

    @Override
    public void resendEmailVerification(AccountType accountType, String email) {
        String normalized = normalize(email);
        findAccount(accountType, normalized)
                .filter(account -> !account.emailVerified())
                .filter(account -> !sentRecently(account, AccountTokenPurpose.EMAIL_VERIFICATION))
                .ifPresent(account -> issue(account, AccountTokenPurpose.EMAIL_VERIFICATION));
    }

    @Override
    @AuditAction("EMAIL_VERIFIED")
    public void verifyEmail(String rawToken) {
        AccountToken token = usable(rawToken, AccountTokenPurpose.EMAIL_VERIFICATION);
        token.setUsedAt(LocalDateTime.now());
        findAccount(token.getAccountType(), token.getEmail()).ifPresent(Account::markVerified);
    }

    @Override
    public void requestPasswordReset(AccountType accountType, String email) {
        String normalized = normalize(email);
        findAccount(accountType, normalized)
                .filter(account -> !sentRecently(account, AccountTokenPurpose.PASSWORD_RESET))
                .ifPresent(account -> issue(account, AccountTokenPurpose.PASSWORD_RESET));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isPasswordResetTokenValid(String rawToken) {
        return rawToken != null && tokens.findByTokenHash(hash(rawToken))
                .filter(token -> token.getPurpose() == AccountTokenPurpose.PASSWORD_RESET)
                .filter(token -> token.isUsableAt(LocalDateTime.now()))
                .isPresent();
    }

    @Override
    @AuditAction("PASSWORD_RESET")
    public void resetPassword(String rawToken, String newPassword) {
        AccountToken token = usable(rawToken, AccountTokenPurpose.PASSWORD_RESET);
        Account account = findAccount(token.getAccountType(), token.getEmail())
                .orElseThrow(InvalidAccountTokenException::new);
        account.changePassword(passwordEncoder.encode(newPassword));
        LocalDateTime now = LocalDateTime.now();
        tokens.findByAccountTypeAndEmailAndPurposeAndUsedAtIsNull(
                        token.getAccountType(), token.getEmail(), AccountTokenPurpose.PASSWORD_RESET)
                .forEach(open -> open.setUsedAt(now));
    }

    private AccountToken usable(String rawToken, AccountTokenPurpose purpose) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidAccountTokenException();
        }
        return tokens.findByTokenHash(hash(rawToken))
                .filter(token -> token.getPurpose() == purpose)
                .filter(token -> token.isUsableAt(LocalDateTime.now()))
                .orElseThrow(InvalidAccountTokenException::new);
    }

    private boolean sentRecently(Account account, AccountTokenPurpose purpose) {
        return tokens.findFirstByAccountTypeAndEmailAndPurposeOrderByIdDesc(account.type(), account.email(), purpose)
                .filter(last -> last.getCreatedAt().isAfter(LocalDateTime.now().minus(RESEND_COOLDOWN)))
                .isPresent();
    }

    private void issue(Account account, AccountTokenPurpose purpose) {
        LocalDateTime now = LocalDateTime.now();
        tokens.findByAccountTypeAndEmailAndPurposeAndUsedAtIsNull(account.type(), account.email(), purpose)
                .forEach(old -> old.setUsedAt(now));

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        AccountToken token = new AccountToken();
        token.setPurpose(purpose);
        token.setAccountType(account.type());
        token.setEmail(account.email());
        token.setTokenHash(hash(raw));
        token.setCreatedAt(now);
        token.setExpiresAt(now.plus(purpose == AccountTokenPurpose.PASSWORD_RESET ? RESET_TTL : VERIFICATION_TTL));
        tokens.save(token);

        String path = purpose == AccountTokenPurpose.PASSWORD_RESET ? "/reset-password" : "/verify-email";
        events.publishEvent(new AccountLinkRequestedEvent(account.email(), account.name(), purpose,
                baseUrl + path + "?token=" + raw));
    }

    private Optional<Account> findAccount(AccountType type, String email) {
        return switch (type) {
            case APPLICANT -> users.findByEmailIgnoreCase(email).map(u -> new Account(type, u.getEmail(),
                    u.getFirstName() + " " + u.getLastName(), u.isEmailVerified(),
                    () -> u.setEmailVerified(true), u::setPasswordHash));
            case FUND_REPRESENTATIVE -> representatives.findByEmailIgnoreCase(email).map(r -> new Account(type,
                    r.getEmail(), r.getFirstName() + " " + r.getLastName(), r.isEmailVerified(),
                    () -> r.setEmailVerified(true), r::setPasswordHash));
            case VOLUNTEER -> volunteers.findByEmail(email).map(v -> new Account(type, v.getEmail(),
                    v.getFirstName() + " " + v.getLastName(), true, () -> { }, v::setPasswordHash));
            case SYSTEM_ADMIN -> admins.findByEmailIgnoreCase(email).map(a -> new Account(type, a.getEmail(),
                    a.getFirstName() + " " + a.getLastName(), true, () -> { }, a::setPasswordHash));
        };
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Account(AccountType type, String email, String name, boolean emailVerified,
                           Runnable verifier, java.util.function.Consumer<String> passwordSetter) {
        void markVerified() { verifier.run(); }
        void changePassword(String hash) { passwordSetter.accept(hash); }
    }
}
