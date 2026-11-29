package com.example.help_bridge.users.profile;

import com.example.help_bridge.users.auth.AccountType;

/** The signed-in person managing their own account. The account is taken from the security context. */
public interface ProfileService {

    record Profile(AccountType type, String firstName, String lastName, String email, String phone,
                   boolean hasPhone, boolean emailChangeable) {}

    Profile current();

    void updateDetails(String firstName, String lastName, String phone);

    /** Throws {@link WrongPasswordException} when the current password is wrong. */
    void changePassword(String currentPassword, String newPassword);

    /**
     * Moves the account to a new e-mail address. The address must be free on the whole platform and has to be
     * confirmed again by the link that is sent to it, so the account is locked until then.
     */
    void changeEmail(String currentPassword, String newEmail);

    class WrongPasswordException extends RuntimeException {
        public WrongPasswordException() {
            super("The current password is wrong");
        }
    }

    class EmailAlreadyUsedException extends RuntimeException {
        public EmailAlreadyUsedException() {
            super("This e-mail already belongs to another account");
        }
    }

    class PhoneAlreadyUsedException extends RuntimeException {
        public PhoneAlreadyUsedException() {
            super("This phone already belongs to another volunteer of the fund");
        }
    }
}
