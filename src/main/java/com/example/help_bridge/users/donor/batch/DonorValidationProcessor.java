package com.example.help_bridge.users.donor.batch;

import org.springframework.batch.infrastructure.item.ItemProcessor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class DonorValidationProcessor implements ItemProcessor<RawDonorCsv, ValidatedDonor> {

    private static final int MIN_NAME_LENGTH = 2;
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^\\+?[0-9]{10,15}$");

    private final long fundraiserId;
    private final Set<String> seenEmails = new HashSet<>();

    public DonorValidationProcessor(Long fundraiserId) {
        if (fundraiserId == null || fundraiserId <= 0) {
            throw new DonorCsvValidationException("Parameter 'fundraiserId' must be positive");
        }
        this.fundraiserId = fundraiserId;
    }

    @Override
    public ValidatedDonor process(RawDonorCsv item) {
        String firstName = trimToEmpty(item.firstName());
        String lastName = trimToEmpty(item.lastName());
        String rawEmail = trimToEmpty(item.email());
        String rawPhone = trimToEmpty(item.phone());

        if (firstName.isEmpty() && lastName.isEmpty() && rawEmail.isEmpty() && rawPhone.isEmpty()) {
            return null;
        }

        validateName(firstName, "firstName");
        validateName(lastName, "lastName");
        String email = validateAndNormalizeEmail(rawEmail);
        String phone = validateAndNormalizePhone(rawPhone);

        if (!seenEmails.add(email)) {
            return null;
        }

        return new ValidatedDonor(fundraiserId, firstName, lastName, email, phone, LocalDateTime.now());
    }

    private static void validateName(String value, String fieldName) {
        if (value.length() < MIN_NAME_LENGTH || value.length() > MAX_NAME_LENGTH) {
            throw new DonorCsvValidationException(
                    "Field '" + fieldName + "' length must be between 2 and 100 characters");
        }
        char firstChar = value.charAt(0);
        if (firstChar == '=' || firstChar == '+' || firstChar == '-' || firstChar == '@') {
            throw new DonorCsvValidationException(
                    "Field '" + fieldName + "' starts with a disallowed formula character");
        }
    }

    private static String validateAndNormalizeEmail(String rawEmail) {
        if (rawEmail.isEmpty() || rawEmail.length() > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.matcher(rawEmail).matches()) {
            throw new DonorCsvValidationException("Invalid donor email: '" + rawEmail + "'");
        }
        return rawEmail.toLowerCase(Locale.ROOT);
    }

    private static String validateAndNormalizePhone(String rawPhone) {
        if (rawPhone.isEmpty()) {
            return null;
        }
        if (!PHONE_PATTERN.matcher(rawPhone).matches()) {
            throw new DonorCsvValidationException("Invalid donor phone: '" + rawPhone + "'");
        }
        return rawPhone;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
