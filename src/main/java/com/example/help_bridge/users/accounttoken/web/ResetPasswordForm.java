package com.example.help_bridge.users.accounttoken.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordForm(
        @NotBlank String token,
        @NotBlank(message = "Вкажіть новий пароль")
        @Size(min = 8, max = 72, message = "Пароль має містити від 8 до 72 символів")
        String password
) {
    @Override
    public String toString() {
        return "ResetPasswordForm[token=****, password=****]";
    }
}
