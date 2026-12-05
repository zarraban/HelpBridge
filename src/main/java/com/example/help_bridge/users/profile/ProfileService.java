package com.example.help_bridge.users.profile;

import com.example.help_bridge.users.auth.AccountType;

public interface ProfileService {

    record Profile(AccountType type, String firstName, String lastName, String email, String phone,
                   boolean hasPhone, boolean emailChangeable) {}

    Profile current();

    void updateDetails(String firstName, String lastName, String phone);

    void changePassword(String currentPassword, String newPassword);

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
