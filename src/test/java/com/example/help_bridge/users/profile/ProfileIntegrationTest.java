package com.example.help_bridge.users.profile;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ProfileIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private final RequestPostProcessor applicant = user("APPLICANT:ivan@test.org").roles("APPLICANT");

    @BeforeEach
    void setUp() {
        jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name, phone)
                values ('ivan@test.org', ?, 'Іван', 'Петренко', '+380501234567')""")
                .param(passwordEncoder.encode("OldPassword1")).update();
    }

    @Test
    void profilePageShowsTheAccount() throws Exception {
        mvc.perform(get("/profile").with(applicant)).andExpect(status().isOk())
                .andExpect(content().string(containsString("ivan@test.org")))
                .andExpect(content().string(containsString("Іван")));
        mvc.perform(get("/profile")).andExpect(status().is3xxRedirection());
    }

    @Test
    void applicantChangesNameAndPhone() throws Exception {
        mvc.perform(post("/profile/details").with(applicant).with(csrf())
                        .param("firstName", "Іванко").param("lastName", "Петрів").param("phone", "+380671112233"))
                .andExpect(redirectedUrl("/profile"));

        var row = jdbc.sql("select first_name, last_name, phone from users").query().singleRow();
        assertThat(row.get("first_name")).isEqualTo("Іванко");
        assertThat(row.get("last_name")).isEqualTo("Петрів");
        assertThat(row.get("phone")).isEqualTo("+380671112233");

        mvc.perform(post("/profile/details").with(applicant).with(csrf())
                        .param("firstName", "").param("lastName", "Петрів").param("phone", "123"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.sql("select first_name from users").query(String.class).single()).isEqualTo("Іванко");
    }

    @Test
    void passwordChangeNeedsTheCurrentPassword() throws Exception {
        mvc.perform(post("/profile/password").with(applicant).with(csrf())
                        .param("currentPassword", "WrongPassword").param("newPassword", "BrandNewPass1"))
                .andExpect(status().isBadRequest())
                .andExpect(model().attributeHasFieldErrorCode("passwordForm", "currentPassword", "password.wrong"));
        assertThat(passwordEncoder.matches("OldPassword1", hash())).isTrue();

        mvc.perform(post("/profile/password").with(applicant).with(csrf())
                        .param("currentPassword", "OldPassword1").param("newPassword", "BrandNewPass1"))
                .andExpect(redirectedUrl("/profile"));
        assertThat(passwordEncoder.matches("BrandNewPass1", hash())).isTrue();

        mvc.perform(post("/login").with(csrf()).param("username", "APPLICANT:ivan@test.org").param("password", "BrandNewPass1"))
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void emailChangeRelocksTheAccountUntilTheNewAddressIsConfirmed() throws Exception {
        mvc.perform(post("/profile/email").with(applicant).with(csrf())
                        .param("currentPassword", "OldPassword1").param("newEmail", "New.Ivan@Test.org"))
                .andExpect(redirectedUrl("/login?emailChanged"));

        var row = jdbc.sql("select email, email_verified from users").query().singleRow();
        assertThat(row.get("email")).isEqualTo("new.ivan@test.org");
        assertThat(row.get("email_verified")).isEqualTo(false);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.sql(
                "select count(*) from mailing_recipient where email = 'new.ivan@test.org'").query(Long.class).single()).isEqualTo(1));
        mvc.perform(post("/login").with(csrf()).param("username", "APPLICANT:new.ivan@test.org").param("password", "OldPassword1"))
                .andExpect(redirectedUrl("/login?unverified"));
    }

    @Test
    void emailChangeIsRefusedForWrongPasswordAndForTakenAddress() throws Exception {
        jdbc.sql("insert into system_admins (email, password_hash, first_name, last_name) values ('boss@test.org', 'h', 'A', 'B')").update();

        mvc.perform(post("/profile/email").with(applicant).with(csrf())
                        .param("currentPassword", "nope").param("newEmail", "free@test.org"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/profile/email").with(applicant).with(csrf())
                        .param("currentPassword", "OldPassword1").param("newEmail", "BOSS@test.org"))
                .andExpect(status().isBadRequest())
                .andExpect(model().attributeHasFieldErrorCode("emailForm", "newEmail", "email.duplicate"));

        assertThat(jdbc.sql("select email from users").query(String.class).single()).isEqualTo("ivan@test.org");
    }

    @Test
    void volunteerCanChangeNameAndPasswordButNotTheEmail() throws Exception {
        long fund = jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Ф', '12121212', 'UA00', 'K', 'K', '+380501112233', 'f@f.org', 'https://f.org', '{}', 'APPROVED') returning id""")
                .query(Long.class).single();
        jdbc.sql("""
                insert into volunteers (fund_id, first_name, last_name, email, phone, status, password_hash)
                values (?, 'Вера', 'Т', 'vera@test.org', '+380671112233', 'ACTIVE', ?)""")
                .params(fund, passwordEncoder.encode("OldPassword1")).update();
        var volunteer = user("VOLUNTEER:vera@test.org").roles("VOLUNTEER");

        mvc.perform(post("/profile/details").with(volunteer).with(csrf())
                        .param("firstName", "Віра").param("lastName", "Т").param("phone", "+380671112233"))
                .andExpect(redirectedUrl("/profile"));
        assertThat(jdbc.sql("select first_name from volunteers").query(String.class).single()).isEqualTo("Віра");
        mvc.perform(post("/profile/email").with(volunteer).with(csrf())
                        .param("currentPassword", "OldPassword1").param("newEmail", "new@test.org"))
                .andExpect(redirectedUrl("/profile"));
        assertThat(jdbc.sql("select email from volunteers").query(String.class).single()).isEqualTo("vera@test.org");
    }

    private String hash() {
        return jdbc.sql("select password_hash from users").query(String.class).single();
    }
}
