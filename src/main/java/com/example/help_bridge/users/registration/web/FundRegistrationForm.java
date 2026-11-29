package com.example.help_bridge.users.registration.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record FundRegistrationForm(
        @NotBlank(message = "Вкажіть ім’я представника")
        @Size(max = 50, message = "Ім’я має містити до 50 символів")
        String firstName,
        @NotBlank(message = "Вкажіть прізвище представника")
        @Size(max = 50, message = "Прізвище має містити до 50 символів")
        String lastName,
        @NotBlank(message = "Вкажіть пароль")
        @Size(min = 8, max = 72, message = "Пароль має містити від 8 до 72 символів")
        String password,
        @NotBlank(message = "Вкажіть повну юридичну назву фонду")
        @Size(min = 2, max = 150, message = "Назва має містити від 2 до 150 символів")
        String fundName,
        @NotBlank(message = "Вкажіть код ЄДРПОУ")
        @Pattern(regexp = "\\d{8}", message = "Код ЄДРПОУ складається рівно з 8 цифр")
        String edrpou,
        @NotBlank(message = "Вкажіть IBAN")
        @Pattern(regexp = "UA\\d{27}", message = "IBAN має вигляд UA та 27 цифр")
        String iban,
        @NotBlank(message = "Вкажіть юридичну адресу")
        @Size(max = 255, message = "Адреса має містити до 255 символів")
        String registeredAddress,
        @NotBlank(message = "Вкажіть фактичну адресу")
        @Size(max = 255, message = "Адреса має містити до 255 символів")
        String actualAddress,
        @NotBlank(message = "Вкажіть корпоративну пошту")
        @Email(message = "Вкажіть коректний email")
        @Size(max = 100, message = "Email має містити до 100 символів")
        String email,
        @NotBlank(message = "Вкажіть телефон організації")
        @Pattern(regexp = "^\\+?\\d{10,13}$", message = "Некоректний формат телефону")
        String phone,
        @NotBlank(message = "Вкажіть сайт")
        @Pattern(regexp = "^(https?://).+", message = "Сайт має починатися з http:// або https://")
        @Size(max = 255, message = "Посилання має містити до 255 символів")
        String website,
        @Size(max = 1000, message = "Забагато посилань на соцмережі")
        String socialMediaLinks
) {
    public static FundRegistrationForm empty() {
        return new FundRegistrationForm("", "", "", "", "", "", "", "", "", "", "", "");
    }

    @Override
    public String toString() {
        return "FundRegistrationForm[firstName=" + firstName + ", lastName=" + lastName + ", password=****"
                + ", fundName=" + fundName + ", edrpou=" + edrpou + ", email=" + email + "]";
    }
}
