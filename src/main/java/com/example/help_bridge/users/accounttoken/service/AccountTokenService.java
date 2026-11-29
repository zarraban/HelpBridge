package com.example.help_bridge.users.accounttoken.service;

import com.example.help_bridge.users.auth.AccountType;

public interface AccountTokenService {

    /** Sends the e-mail confirmation link to a freshly registered account. */
    void sendEmailVerification(AccountType accountType, String email);

    /** Confirms the e-mail behind the token; throws InvalidAccountTokenException for a bad/expired/used token. */
    void verifyEmail(String rawToken);

    /** Sends the confirmation link again if the account exists and is still unconfirmed. Silent otherwise. */
    void resendEmailVerification(AccountType accountType, String email);

    /** Sends a password reset link if the account exists. Silent otherwise, so accounts cannot be enumerated. */
    void requestPasswordReset(AccountType accountType, String email);

    boolean isPasswordResetTokenValid(String rawToken);

    /** Sets a new password and burns every reset token of the account. */
    void resetPassword(String rawToken, String newPassword);
}
