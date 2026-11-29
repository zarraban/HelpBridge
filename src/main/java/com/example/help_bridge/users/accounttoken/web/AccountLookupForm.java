package com.example.help_bridge.users.accounttoken.web;

import com.example.help_bridge.users.auth.AccountType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AccountLookupForm(
        @NotNull(message = "Оберіть тип облікового запису")
        AccountType accountType,
        @NotBlank(message = "Вкажіть email")
        @Email(message = "Вкажіть коректний email")
        @Size(max = 100, message = "Email має містити до 100 символів")
        String email
) {
    public static AccountLookupForm empty() {
        return new AccountLookupForm(AccountType.APPLICANT, "");
    }
}
