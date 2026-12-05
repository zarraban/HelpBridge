package com.example.help_bridge.users.accounttoken.service;

import com.example.help_bridge.users.auth.AccountType;

public interface AccountTokenService {

    void sendEmailVerification(AccountType accountType, String email);

    void verifyEmail(String rawToken);

    void resendEmailVerification(AccountType accountType, String email);

    void requestPasswordReset(AccountType accountType, String email);

    boolean isPasswordResetTokenValid(String rawToken);

    void resetPassword(String rawToken, String newPassword);
}
