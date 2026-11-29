package com.example.help_bridge.users.accounttoken;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class AccountTokenIntegrationTest {

    private static final String PASSWORD = "StrongPass1";
    private static final Pattern LINK = Pattern.compile("(/(?:verify-email|reset-password)\\?token=[\\w-]+)");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void applicantCannotLogInUntilEmailIsConfirmed() throws Exception {
        register("new@test.org");
        assertThat(jdbc.sql("select email_verified from users").query(Boolean.class).single()).isFalse();

        mockMvc.perform(login("APPLICANT", "new@test.org", PASSWORD))
                .andExpect(redirectedUrl("/login?unverified"));

        mockMvc.perform(get(linkFor("new@test.org"))).andExpect(status().isOk());
        assertThat(jdbc.sql("select email_verified from users").query(Boolean.class).single()).isTrue();

        mockMvc.perform(login("APPLICANT", "new@test.org", PASSWORD)).andExpect(redirectedUrl("/home"));
    }

    @Test
    void apiLoginIssuesNoTokenUntilEmailIsConfirmedAndTokenThenWorks() throws Exception {
        register("api@test.org");
        String body = "{\"accountType\":\"APPLICANT\",\"email\":\"api@test.org\",\"password\":\"" + PASSWORD + "\"}";

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(linkFor("api@test.org"))).andExpect(status().isOk());

        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = response.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/v1/requests")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/requests").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    @Test
    void passwordResetPagesAreNotPartOfTheApiAndNeedNoLogin() throws Exception {
        // The one-time-link pages live in the session-based web chain; a bearer token neither is needed nor changes anything.
        mockMvc.perform(get("/forgot-password")).andExpect(status().isOk());
        mockMvc.perform(get("/api/forgot-password")).andExpect(status().isUnauthorized());
    }

    @Test
    void fundRepresentativeMustConfirmEmailToo() throws Exception {
        mockMvc.perform(post("/register/fund").with(csrf())
                        .param("firstName", "Олена").param("lastName", "Коваль").param("password", PASSWORD)
                        .param("fundName", "Фонд").param("edrpou", "12345678")
                        .param("iban", "UA213223130000026007233566001")
                        .param("registeredAddress", "Київ").param("actualAddress", "Київ")
                        .param("email", "rep@fund.org").param("phone", "+380441234567")
                        .param("website", "https://fund.org"))
                .andExpect(redirectedUrl("/login?registeredFund"));

        mockMvc.perform(login("FUND_REPRESENTATIVE", "rep@fund.org", PASSWORD)).andExpect(redirectedUrl("/login?unverified"));
        mockMvc.perform(get(linkFor("rep@fund.org"))).andExpect(status().isOk());
        mockMvc.perform(login("FUND_REPRESENTATIVE", "rep@fund.org", PASSWORD)).andExpect(redirectedUrl("/home"));
    }

    @Test
    void confirmationLinkWorksOnlyOnceAndBadTokensAreRejected() throws Exception {
        register("once@test.org");
        String link = linkFor("once@test.org");

        mockMvc.perform(get(link)).andExpect(status().isOk());
        mockMvc.perform(get(link)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/verify-email?token=nonsense")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/verify-email")).andExpect(status().isBadRequest());
    }

    @Test
    void passwordResetChangesPasswordAndTokenIsSingleUse() throws Exception {
        jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values ('forgot@test.org', ?, 'Ivan', 'Petrenko')""").param(passwordEncoder.encode("OldPassword1")).update();

        mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("accountType", "APPLICANT").param("email", "Forgot@Test.org"))
                .andExpect(status().isOk());
        String link = linkFor("forgot@test.org");
        String token = link.substring(link.indexOf("token=") + 6);

        mockMvc.perform(get(link)).andExpect(status().isOk()).andExpect(view().name("account/reset-password"));
        mockMvc.perform(post("/reset-password").with(csrf()).param("token", token).param("password", "short"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/reset-password").with(csrf()).param("token", token).param("password", "BrandNewPass1"))
                .andExpect(redirectedUrl("/login?passwordReset"));

        mockMvc.perform(login("APPLICANT", "forgot@test.org", "OldPassword1")).andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(login("APPLICANT", "forgot@test.org", "BrandNewPass1")).andExpect(redirectedUrl("/home"));
        mockMvc.perform(post("/reset-password").with(csrf()).param("token", token).param("password", "AnotherPass1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(link)).andExpect(status().isBadRequest());
    }

    @Test
    void passwordResetForUnknownAccountLooksTheSameAndSendsNothing() throws Exception {
        mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("accountType", "APPLICANT").param("email", "ghost@test.org"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("sent", true));

        Thread.sleep(500);
        assertThat(jdbc.sql("select count(*) from account_tokens").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select count(*) from mailing_task").query(Long.class).single()).isZero();
    }

    @Test
    void passwordResetWorksForVolunteersAndAdminsToo() throws Exception {
        jdbc.sql("""
                insert into system_admins (email, password_hash, first_name, last_name)
                values ('boss@test.org', ?, 'Test', 'Admin')""").param(passwordEncoder.encode("OldPassword1")).update();

        mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("accountType", "SYSTEM_ADMIN").param("email", "boss@test.org")).andExpect(status().isOk());
        String link = linkFor("boss@test.org");
        mockMvc.perform(post("/reset-password").with(csrf())
                        .param("token", link.substring(link.indexOf("token=") + 6)).param("password", "BrandNewPass1"))
                .andExpect(redirectedUrl("/login?passwordReset"));

        mockMvc.perform(login("SYSTEM_ADMIN", "boss@test.org", "BrandNewPass1")).andExpect(redirectedUrl("/home"));
    }

    @Test
    void resendOnlySendsForUnconfirmedAccounts() throws Exception {
        jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values ('done@test.org', 'hash', 'Ivan', 'Petrenko')""").update();

        mockMvc.perform(post("/resend-verification").with(csrf())
                        .param("accountType", "APPLICANT").param("email", "done@test.org"))
                .andExpect(status().isOk());

        Thread.sleep(500);
        assertThat(jdbc.sql("select count(*) from account_tokens").query(Long.class).single()).isZero();
    }

    private void register(String email) throws Exception {
        mockMvc.perform(post("/register/applicant").with(csrf())
                        .param("firstName", "Ivan").param("lastName", "Petrenko")
                        .param("email", email).param("phone", "+380501234567").param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?registered"));
    }

    private MockHttpServletRequestBuilder login(String type, String email, String password) {
        return post("/login").with(csrf()).param("username", type + ":" + email).param("password", password);
    }

    /** Reads the one-time link out of the e-mail that was queued for the address. */
    private String linkFor(String email) {
        String[] body = new String[1];
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            var bodies = jdbc.sql("""
                    select t.message_body from mailing_task t join mailing_recipient r on r.task_id = t.id
                    where r.email = ? order by t.id desc""").param(email).query(String.class).list();
            assertThat(bodies).isNotEmpty();
            body[0] = bodies.getFirst();
        });
        Matcher matcher = LINK.matcher(body[0]);
        assertThat(matcher.find()).as("link in: " + body[0]).isTrue();
        return matcher.group(1);
    }
}
