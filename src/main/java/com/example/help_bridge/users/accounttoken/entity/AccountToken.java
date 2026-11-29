package com.example.help_bridge.users.accounttoken.entity;

import com.example.help_bridge.users.accounttoken.event.AccountTokenPurpose;
import com.example.help_bridge.users.auth.AccountType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** One-time token, stored only as a SHA-256 hash, for confirming an e-mail or resetting a password. */
@Entity
@Table(name = "account_tokens",
        uniqueConstraints = @UniqueConstraint(name = "uk_account_tokens_hash", columnNames = "token_hash"),
        indexes = @Index(name = "idx_account_tokens_account", columnList = "account_type, email, purpose"))
@Getter
@Setter
@NoArgsConstructor
public class AccountToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AccountTokenPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 30)
    private AccountType accountType;

    @Column(nullable = false, length = 100)
    private String email;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    public boolean isUsableAt(LocalDateTime now) {
        return usedAt == null && expiresAt.isAfter(now);
    }
}
