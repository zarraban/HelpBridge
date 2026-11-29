package com.example.help_bridge.users.profile;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Forms of the profile page. */
public final class ProfileForms {

    private ProfileForms() {}

    public record DetailsForm(
            @NotBlank(message = "Вкажіть ім’я") @Size(max = 50, message = "Ім’я має містити до 50 символів") String firstName,
            @NotBlank(message = "Вкажіть прізвище") @Size(max = 50, message = "Прізвище має містити до 50 символів") String lastName,
            @Pattern(regexp = "^$|^\\+380\\d{9}$", message = "Вкажіть телефон у форматі +380XXXXXXXXX") String phone) {}

    public record PasswordForm(
            @NotBlank(message = "Вкажіть поточний пароль") String currentPassword,
            @NotBlank(message = "Вкажіть новий пароль")
            @Size(min = 8, max = 72, message = "Пароль має містити від 8 до 72 символів") String newPassword) {
        @Override
        public String toString() {
            return "PasswordForm[****]";
        }
    }

    public record EmailForm(
            @NotBlank(message = "Вкажіть поточний пароль") String currentPassword,
            @NotBlank(message = "Вкажіть новий email") @Email(message = "Вкажіть коректний email")
            @Size(max = 100, message = "Email має містити до 100 символів") String newEmail) {
        @Override
        public String toString() {
            return "EmailForm[newEmail=" + newEmail + ", currentPassword=****]";
        }
    }
}
