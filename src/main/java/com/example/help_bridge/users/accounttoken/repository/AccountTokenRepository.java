package com.example.help_bridge.users.accounttoken.repository;

import com.example.help_bridge.users.accounttoken.entity.AccountToken;
import com.example.help_bridge.users.accounttoken.event.AccountTokenPurpose;
import com.example.help_bridge.users.auth.AccountType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    Optional<AccountToken> findByTokenHash(String tokenHash);

    List<AccountToken> findByAccountTypeAndEmailAndPurposeAndUsedAtIsNull(
            AccountType accountType, String email, AccountTokenPurpose purpose);

    Optional<AccountToken> findFirstByAccountTypeAndEmailAndPurposeOrderByIdDesc(
            AccountType accountType, String email, AccountTokenPurpose purpose);
}
