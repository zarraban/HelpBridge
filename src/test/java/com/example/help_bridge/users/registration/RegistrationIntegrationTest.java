package com.example.help_bridge.users.registration;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class RegistrationIntegrationTest {

    private static final String PASSWORD = "StrongPass1";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registrationPages_ArePublic() throws Exception {
        mockMvc.perform(get("/register")).andExpect(status().isOk());
        mockMvc.perform(get("/register/applicant")).andExpect(status().isOk());
        mockMvc.perform(get("/register/fund")).andExpect(status().isOk());
    }

    @Test
    void registerApplicant_ShouldSaveHashedPasswordLowercaseEmailAndRedirectToLogin() throws Exception {
        mockMvc.perform(applicant("Ivan.Petrenko@Test.org"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"));

        Map<String, Object> row = jdbc.sql("select * from users").query().singleRow();
        assertThat(row.get("email")).isEqualTo("ivan.petrenko@test.org");
        assertThat(row.get("first_name")).isEqualTo("Ivan");
        assertThat(row.get("last_name")).isEqualTo("Petrenko");
        assertThat(row.get("phone")).isEqualTo("+380501234567");
        assertThat(row.get("password_hash")).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, (String) row.get("password_hash"))).isTrue();
    }

    @Test
    void registerApplicant_WithInvalidFields_ShouldReturnFormAndSaveNothing() throws Exception {
        mockMvc.perform(post("/register/applicant").with(csrf())
                        .param("firstName", "").param("lastName", "P")
                        .param("email", "not-an-email").param("phone", "123").param("password", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("register/applicant"))
                .andExpect(model().attributeHasFieldErrors("form", "firstName", "email", "phone", "password"));

        assertThat(count("users")).isZero();
    }

    @Test
    void registerApplicant_WithDuplicateEmailInAnyCase_ShouldBeRejectedWithMessage() throws Exception {
        mockMvc.perform(applicant("dup@test.org")).andExpect(status().is3xxRedirection());

        mockMvc.perform(applicant("DUP@test.org"))
                .andExpect(status().isConflict())
                .andExpect(view().name("register/applicant"))
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "email.duplicate"));

        assertThat(count("users")).isEqualTo(1);
    }

    @Test
    void registerApplicant_WithEmailOfAnotherRole_ShouldBeRejected() throws Exception {
        jdbc.sql("""
                insert into system_admins (email, password_hash, first_name, last_name)
                values ('admin@test.org', 'hash', 'Test', 'Admin')""").update();

        mockMvc.perform(applicant("admin@test.org"))
                .andExpect(status().isConflict())
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "email.duplicate"));

        assertThat(count("users")).isZero();
    }

    @Test
    void registerFund_ShouldCreatePendingFundWithRepresentativeAndRedirectToLogin() throws Exception {
        mockMvc.perform(fund("Rep@Fund.org", "12345678"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registeredFund"));

        Map<String, Object> fund = jdbc.sql("select * from funds").query().singleRow();
        assertThat(fund.get("status")).isEqualTo("PENDING_APPROVAL");
        assertThat(fund.get("edrpou")).isEqualTo("12345678");
        assertThat(fund.get("fund_name")).isEqualTo("Фонд Допомоги");
        assertThat(fund.get("bank_detail")).isEqualTo("UA213223130000026007233566001");
        assertThat(fund.get("registered_address")).isEqualTo("Київ, Хрещатик 1");
        assertThat(fund.get("actual_address")).isEqualTo("Київ, Хрещатик 2");
        assertThat(fund.get("corp_email")).isEqualTo("rep@fund.org");
        assertThat(String.valueOf(fund.get("social_media_urls"))).contains("facebook", "instagram");

        Map<String, Object> rep = jdbc.sql("select * from fund_representatives").query().singleRow();
        assertThat(rep.get("email")).isEqualTo("rep@fund.org");
        assertThat(rep.get("fund_id")).isEqualTo(fund.get("id"));
        assertThat(passwordEncoder.matches(PASSWORD, (String) rep.get("password_hash"))).isTrue();
    }

    @Test
    void registerFund_WithInvalidFields_ShouldReturnFormAndSaveNothing() throws Exception {
        mockMvc.perform(post("/register/fund").with(csrf())
                        .param("firstName", "Олена").param("lastName", "Коваль").param("password", "short")
                        .param("fundName", "Фонд").param("edrpou", "12AB").param("iban", "PL123")
                        .param("registeredAddress", "").param("actualAddress", "")
                        .param("email", "bad").param("phone", "1").param("website", "ftp://x"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("register/fund"))
                .andExpect(model().attributeHasFieldErrors("form", "password", "edrpou", "iban",
                        "registeredAddress", "actualAddress", "email", "phone", "website"));

        assertThat(count("funds")).isZero();
        assertThat(count("fund_representatives")).isZero();
    }

    @Test
    void registerFund_WithInvalidSocialLink_ShouldBeRejected() throws Exception {
        mockMvc.perform(fund("rep@fund.org", "12345678").param("socialMediaLinks", "facebook.com/fund"))
                .andExpect(status().isBadRequest())
                .andExpect(model().attributeHasFieldErrorCode("form", "socialMediaLinks", "socialMediaLinks.invalid"));

        assertThat(count("funds")).isZero();
    }

    @Test
    void registerFund_WithDuplicateEmail_ShouldBeRejected() throws Exception {
        mockMvc.perform(applicant("shared@test.org")).andExpect(status().is3xxRedirection());

        mockMvc.perform(fund("shared@test.org", "12345678"))
                .andExpect(status().isConflict())
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "email.duplicate"));

        assertThat(count("funds")).isZero();
    }

    @Test
    void registerFund_WithDuplicateEdrpou_ShouldBeRejected() throws Exception {
        mockMvc.perform(fund("first@fund.org", "12345678")).andExpect(status().is3xxRedirection());

        mockMvc.perform(fund("second@fund.org", "12345678"))
                .andExpect(status().isConflict())
                .andExpect(model().attributeHasFieldErrorCode("form", "edrpou", "edrpou.duplicate"));

        assertThat(count("funds")).isEqualTo(1);
        assertThat(count("fund_representatives")).isEqualTo(1);
    }

    private MockHttpServletRequestBuilder applicant(String email) {
        return post("/register/applicant").with(csrf())
                .param("firstName", "Ivan").param("lastName", "Petrenko")
                .param("email", email).param("phone", "+380501234567").param("password", PASSWORD);
    }

    private MockHttpServletRequestBuilder fund(String email, String edrpou) {
        return post("/register/fund").with(csrf())
                .param("firstName", "Олена").param("lastName", "Коваль").param("password", PASSWORD)
                .param("fundName", "Фонд Допомоги").param("edrpou", edrpou)
                .param("iban", "UA213223130000026007233566001")
                .param("registeredAddress", "Київ, Хрещатик 1").param("actualAddress", "Київ, Хрещатик 2")
                .param("email", email).param("phone", "+380441234567").param("website", "https://fund.org")
                .param("socialMediaLinks", "https://facebook.com/fund\nhttps://www.instagram.com/fund");
    }

    private long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }
}
