package com.example.help_bridge.users.donor.batch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DonorValidationProcessorTest {

    @Test
    void normalizesValidFieldsAndConvertsBlankPhoneToNull() {
        DonorValidationProcessor processor = new DonorValidationProcessor(15L);

        ValidatedDonor first = processor.process(
                new RawDonorCsv("  Олена ", " Коваленко  ", " Olena@Donor.TEST ", " +380501234567 "));
        ValidatedDonor second = processor.process(
                new RawDonorCsv("Андрій", "Мельник", "andrii@donor.test", "   "));

        assertThat(first).isNotNull();
        assertThat(first.fundraiserId()).isEqualTo(15L);
        assertThat(first.firstName()).isEqualTo("Олена");
        assertThat(first.lastName()).isEqualTo("Коваленко");
        assertThat(first.email()).isEqualTo("olena@donor.test");
        assertThat(first.phone()).isEqualTo("+380501234567");

        assertThat(second).isNotNull();
        assertThat(second.phone()).isNull();
    }

    @Test
    void filtersDuplicateEmailsCaseInsensitivelyAndBlankRows() {
        DonorValidationProcessor processor = new DonorValidationProcessor(15L);

        ValidatedDonor first = processor.process(
                new RawDonorCsv("Олена", "Коваленко", "olena@donor.test", "+380501234567"));
        ValidatedDonor duplicate = processor.process(
                new RawDonorCsv("Олена", "Інша", "OLENA@donor.test", null));
        ValidatedDonor blankRow = processor.process(
                new RawDonorCsv(" ", "", null, "  "));

        assertThat(first).isNotNull();
        assertThat(duplicate).isNull();
        assertThat(blankRow).isNull();
    }

    @Test
    void rejectsMalformedEmailInvalidPhoneShortNameAndFormulaPrefix() {
        DonorValidationProcessor processor = new DonorValidationProcessor(15L);

        assertThatThrownBy(() -> processor.process(
                new RawDonorCsv("Іван", "Петренко", "invalid-email", "+380501234567")))
                .isInstanceOf(DonorCsvValidationException.class);

        assertThatThrownBy(() -> processor.process(
                new RawDonorCsv("Іван", "Петренко", "ivan@donor.test", "12-abc")))
                .isInstanceOf(DonorCsvValidationException.class);

        assertThatThrownBy(() -> processor.process(
                new RawDonorCsv("І", "Петренко", "ivan@donor.test", null)))
                .isInstanceOf(DonorCsvValidationException.class);

        assertThatThrownBy(() -> processor.process(
                new RawDonorCsv("=CMD()", "Петренко", "ivan@donor.test", null)))
                .isInstanceOf(DonorCsvValidationException.class);

        assertThatThrownBy(() -> new DonorValidationProcessor(0L))
                .isInstanceOf(DonorCsvValidationException.class);
    }
}
