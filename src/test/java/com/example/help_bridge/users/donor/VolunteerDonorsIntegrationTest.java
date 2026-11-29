package com.example.help_bridge.users.donor;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A volunteer keeps the donor list of the fundraisers they work on and mails it. */
@IntegrationTest
class VolunteerDonorsIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;

    private final RequestPostProcessor vera = user("VOLUNTEER:vera@fund.test").roles("VOLUNTEER");
    private final RequestPostProcessor oleh = user("VOLUNTEER:oleh@fund.test").roles("VOLUNTEER");
    private long fundraiserId;
    private long otherFundraiserId;
    private long fundId;

    private long fund(String edrpou) {
        return jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд ' || ?, ?, 'UA00', 'K', 'K', '+380501112233', 'f@f.org', 'https://f.org', '{}', 'APPROVED')
                returning id""").params(edrpou, edrpou).query(Long.class).single();
    }

    private long volunteer(long fund, String email) {
        return jdbc.sql("""
                insert into volunteers (fund_id, first_name, last_name, email, phone, status, password_hash)
                values (?, 'Вол', 'Онтер', ?, '+380671112233', 'ACTIVE', 'hash') returning id""")
                .params(fund, email).query(Long.class).single();
    }

    private long fundraiser(long fundId, String number) {
        long applicant = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values (?, 'h', 'A', 'B') returning id""").param(number + "@a.test").query(Long.class).single();
        long request = jdbc.sql("""
                insert into requests (version, assistance_type_code, amount, deadline, situation_description, need_description,
                                      institution_name, application_number, data_processing_consent, created_at, status, user_id, fund_id)
                values (0, 'MEDICAL', 100, '2099-01-01', 'С', 'П', 'Л', ?, true, now(), 'IN_PROGRESS', ?, ?) returning id""")
                .params(number, applicant, fundId).query(Long.class).single();
        return jdbc.sql("insert into fundraiser (request_id, status, created_at) values (?, 'IN_PROGRESS', now()) returning id")
                .param(request).query(Long.class).single();
    }

    private void assign(long fundraiser, long volunteer, String status) {
        jdbc.sql("insert into fundraiser_assignment (fundraiser_id, volunteer_id, status, assigned_at) values (?, ?, ?, now())")
                .params(fundraiser, volunteer, status).update();
    }

    @BeforeEach
    void setUp() {
        fundId = fund("11111111");
        long other = fund("22222222");
        long veraId = volunteer(fundId, "vera@fund.test");
        long olehId = volunteer(other, "oleh@fund.test");
        fundraiserId = fundraiser(fundId, "R1");
        otherFundraiserId = fundraiser(other, "R2");
        assign(fundraiserId, veraId, "ACTIVE");
        assign(otherFundraiserId, olehId, "ACTIVE");
    }

    private long donorsOf(long fundraiser) {
        return jdbc.sql("select count(*) from donors where fundraiser_id = ?").param(fundraiser).query(Long.class).single();
    }

    @Test
    void volunteerAddsEditsAndDeletesDonorsOfTheirFundraiser() throws Exception {
        mvc.perform(get("/my/fundraisers/{id}/donors", fundraiserId).with(vera)).andExpect(status().isOk());

        mvc.perform(post("/my/fundraisers/{id}/donors/new", fundraiserId).with(vera).with(csrf())
                        .param("firstName", "Дмитро").param("lastName", "Донор").param("email", "donor@test.org")
                        .param("phone", "+380501234567"))
                .andExpect(redirectedUrl("/my/fundraisers/" + fundraiserId + "/donors"));
        long donorId = jdbc.sql("select id from donors").query(Long.class).single();
        mvc.perform(get("/my/fundraisers/{id}/donors", fundraiserId).with(vera))
                .andExpect(content().string(containsString("donor@test.org")));

        mvc.perform(post("/my/fundraisers/{id}/donors/{d}/edit", fundraiserId, donorId).with(vera).with(csrf())
                        .param("firstName", "Дмитро").param("lastName", "Змінений").param("email", "donor@test.org").param("phone", ""))
                .andExpect(redirectedUrl("/my/fundraisers/" + fundraiserId + "/donors"));
        assertThat(jdbc.sql("select last_name from donors").query(String.class).single()).isEqualTo("Змінений");

        mvc.perform(get("/my/fundraisers/{id}/donors/{d}/delete", fundraiserId, donorId).with(vera)).andExpect(status().isOk());
        mvc.perform(post("/my/fundraisers/{id}/donors/{d}/delete", fundraiserId, donorId).with(vera).with(csrf()))
                .andExpect(redirectedUrl("/my/fundraisers/" + fundraiserId + "/donors"));
        assertThat(donorsOf(fundraiserId)).isZero();
    }

    @Test
    void invalidDonorIsNotSaved() throws Exception {
        mvc.perform(post("/my/fundraisers/{id}/donors/new", fundraiserId).with(vera).with(csrf())
                        .param("firstName", "").param("lastName", "D").param("email", "bad").param("phone", "12"))
                .andExpect(status().isOk());
        assertThat(donorsOf(fundraiserId)).isZero();
    }

    @Test
    void volunteerCannotTouchDonorsOfAFundraiserTheyDoNotWorkOn() throws Exception {
        jdbc.sql("""
                insert into donors (fundraiser_id, first_name, last_name, email, created_at)
                values (?, 'Чужий', 'Донор', 'foreign@test.org', now())""").param(otherFundraiserId).update();
        long foreignDonor = jdbc.sql("select id from donors").query(Long.class).single();

        mvc.perform(get("/my/fundraisers/{id}/donors", otherFundraiserId).with(vera))
                .andExpect(redirectedUrl("/my/assignments")).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/my/fundraisers/{id}/donors/new", otherFundraiserId).with(vera).with(csrf())
                        .param("firstName", "Дмитро").param("lastName", "Донор").param("email", "x@test.org"))
                .andExpect(redirectedUrl("/my/assignments"));
        // Another fundraiser's donor through the path of a fundraiser they do work on.
        mvc.perform(post("/my/fundraisers/{id}/donors/{d}/delete", fundraiserId, foreignDonor).with(vera).with(csrf()))
                .andExpect(redirectedUrl("/my/assignments"));
        assertThat(donorsOf(otherFundraiserId)).isEqualTo(1);
        assertThat(donorsOf(fundraiserId)).isZero();
    }

    @Test
    void returnedAssignmentGivesNoAccessButCompletedOneStillDoes() throws Exception {
        jdbc.sql("update fundraiser_assignment set status = 'RETURNED' where fundraiser_id = ?").param(fundraiserId).update();
        mvc.perform(get("/my/fundraisers/{id}/donors", fundraiserId).with(vera)).andExpect(redirectedUrl("/my/assignments"));

        jdbc.sql("update fundraiser_assignment set status = 'COMPLETED' where fundraiser_id = ?").param(fundraiserId).update();
        mvc.perform(get("/my/fundraisers/{id}/donors", fundraiserId).with(vera)).andExpect(status().isOk());
    }

    @Test
    void volunteerMailsTheDonorsOfTheirFundraiser() throws Exception {
        mvc.perform(get("/my/fundraisers/{id}/mail", fundraiserId).with(vera)).andExpect(status().isOk())
                .andExpect(content().string(containsString("немає донорів")));

        jdbc.sql("""
                insert into donors (fundraiser_id, first_name, last_name, email, created_at)
                values (?, 'Дмитро', 'Донор', 'donor-mail@test.org', now())""").param(fundraiserId).update();
        mvc.perform(post("/my/fundraisers/{id}/mail", fundraiserId).with(vera).with(csrf())
                        .param("subject", "Допоможіть зі збором").param("message", "Збір відкрито, дякуємо!"))
                .andExpect(redirectedUrl("/my/fundraisers/" + fundraiserId)).andExpect(flash().attributeExists("message"));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.sql(
                "select count(*) from mailing_recipient where email = 'donor-mail@test.org'").query(Long.class).single()).isEqualTo(1));

        mvc.perform(post("/my/fundraisers/{id}/mail", otherFundraiserId).with(vera).with(csrf())
                        .param("subject", "S").param("message", "M"))
                .andExpect(redirectedUrl("/my/assignments"));
    }

    @Test
    void apiAllowsTheVolunteerOnTheirFundraiserOnly() throws Exception {
        String body = "{\"fundraiserId\":%d,\"firstName\":\"Дмитро\",\"lastName\":\"Донор\",\"email\":\"api@test.org\"}";
        mvc.perform(post("/api/donors").with(vera).contentType(MediaType.APPLICATION_JSON).content(body.formatted(fundraiserId)))
                .andExpect(status().isCreated());
        long donorId = jdbc.sql("select id from donors").query(Long.class).single();

        mvc.perform(post("/api/donors").with(vera).contentType(MediaType.APPLICATION_JSON).content(body.formatted(otherFundraiserId)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/donors").with(oleh).contentType(MediaType.APPLICATION_JSON).content(body.formatted(fundraiserId)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/donors/{id}", donorId).with(oleh)).andExpect(status().isForbidden());
        mvc.perform(get("/api/donors/{id}", donorId).with(vera)).andExpect(status().isOk());
        // The donor list as a whole stays with the administrator, and a donor cannot be moved to a foreign fundraiser.
        mvc.perform(get("/api/donors").with(vera)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/donors/{id}", donorId).with(vera).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(otherFundraiserId))).andExpect(status().isForbidden());
        assertThat(donorsOf(fundraiserId)).isEqualTo(1);
    }

    @Test
    void volunteerSeesTheDonorLinksOnTheFundraiserPageAndApplicantContact() throws Exception {
        mvc.perform(get("/my/fundraisers/{id}", fundraiserId).with(vera)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/my/fundraisers/" + fundraiserId + "/donors")))
                .andExpect(content().string(containsString("/my/fundraisers/" + fundraiserId + "/mail")))
                .andExpect(content().string(containsString("R1@a.test")));
    }
}
