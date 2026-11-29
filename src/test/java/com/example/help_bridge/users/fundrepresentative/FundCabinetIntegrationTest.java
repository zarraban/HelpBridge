package com.example.help_bridge.users.fundrepresentative;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What a fund's representative does for the fund: correct a rejected application, add a colleague. */
@IntegrationTest
class FundCabinetIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private final RequestPostProcessor rep = user("FUND_REPRESENTATIVE:rep@fund.test").roles("FUND_REPRESENTATIVE");
    private long fundId;

    private long fund(String edrpou, String status) {
        return jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд ' || ?, ?, 'UA00', 'Київ', 'Київ', '+380501112233', 'f@f.org', 'https://f.org', '{}', ?)
                returning id""").params(edrpou, edrpou, status).query(Long.class).single();
    }

    @BeforeEach
    void setUp() {
        fundId = fund("11111111", "REJECTED");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@fund.test', '+380501112233', ?, ?)""")
                .params(passwordEncoder.encode("StrongPass1"), fundId).update();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder resubmit(String edrpou) {
        return post("/funds/{id}/resubmit", fundId).with(rep).with(csrf())
                .param("fundName", "Виправлена назва").param("edrpou", edrpou)
                .param("bankDetail", "UA213223130000026007233566001")
                .param("registeredAddress", "Київ, Хрещатик 1").param("actualAddress", "Київ, Хрещатик 2")
                .param("phoneNumber", "+380441234567").param("corpEmail", "fix@fund.org")
                .param("website", "https://fund.org");
    }

    private void approve() {
        jdbc.sql("update funds set status = 'APPROVED' where id = ?").param(fundId).update();
    }

    @Test
    void representativeOfAFundThatIsNotApprovedSeesOnlyTheStatusOfTheApplication() throws Exception {
        for (String status : new String[]{"PENDING_APPROVAL", "REJECTED"}) {
            jdbc.sql("update funds set status = ? where id = ?").params(status, fundId).update();
            String own = "/funds/" + fundId;

            mvc.perform(get(own).with(rep)).andExpect(status().isOk());
            mvc.perform(get("/profile").with(rep)).andExpect(status().isOk());
            for (String page : new String[]{"/home", "/", "/team", "/team/representatives", "/fundraisers", "/report",
                    "/requests", "/funds", own + "/edit", own + "/description", own + "/report",
                    own + "/volunteers", own + "/volunteers/new"}) {
                mvc.perform(get(page).with(rep)).andExpect(redirectedUrl(own));
            }
            mvc.perform(post(own + "/volunteers").with(rep).with(csrf())
                            .param("firstName", "Ivan").param("lastName", "P").param("email", "v@test.org")
                            .param("phone", "+380671112233").param("password", "StrongPass1"))
                    .andExpect(redirectedUrl(own));
            // The same through the API.
            mvc.perform(get("/api/funds/{id}/volunteers", fundId).with(rep)).andExpect(status().isForbidden());
            mvc.perform(post("/api/funds/{id}/volunteers", fundId).with(rep).contentType("application/json")
                            .content("{\"firstName\":\"Ivan\",\"lastName\":\"P\",\"email\":\"v@test.org\","
                                    + "\"phone\":\"+380671112233\",\"password\":\"StrongPass1\"}"))
                    .andExpect(status().isForbidden());
        }
        assertThat(jdbc.sql("select count(*) from volunteers").query(Long.class).single()).isZero();
    }

    @Test
    void onlyAfterApprovalTheRepresentativeGetsTheWholeCabinet() throws Exception {
        approve();
        mvc.perform(get("/team").with(rep)).andExpect(redirectedUrl("/funds/" + fundId + "/volunteers"));
        mvc.perform(get("/funds/{id}/volunteers", fundId).with(rep)).andExpect(status().isOk());
        mvc.perform(get("/fundraisers").with(rep)).andExpect(status().isOk());
        mvc.perform(get("/funds/{id}/report", fundId).with(rep)).andExpect(status().isOk());
        mvc.perform(get("/requests").with(rep)).andExpect(status().isOk());
        mvc.perform(get("/funds/{id}/edit", fundId).with(rep)).andExpect(status().isOk());
    }

    @Test
    void administratorDoesNotManageVolunteersOfAFund() throws Exception {
        approve();
        var admin = user("SYSTEM_ADMIN:root@test.org").roles("SYSTEM_ADMIN");

        mvc.perform(get("/funds/{id}/volunteers", fundId).with(admin)).andExpect(status().isForbidden());
        mvc.perform(post("/funds/{id}/volunteers", fundId).with(admin).with(csrf())
                        .param("firstName", "Ivan").param("lastName", "P").param("email", "v@test.org")
                        .param("phone", "+380671112233").param("password", "StrongPass1"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/funds/{id}/volunteers", fundId).with(admin).contentType("application/json")
                        .content("{\"firstName\":\"Ivan\",\"lastName\":\"P\",\"email\":\"v@test.org\","
                                + "\"phone\":\"+380671112233\",\"password\":\"StrongPass1\"}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.sql("select count(*) from volunteers").query(Long.class).single()).isZero();
    }

    @Test
    void rejectedFundCorrectsItsDataAndGoesBackToThePendingQueue() throws Exception {
        mvc.perform(get("/funds/{id}/resubmit", fundId).with(rep)).andExpect(status().isOk());

        mvc.perform(resubmit("33333333")).andExpect(redirectedUrl("/funds/" + fundId));

        var row = jdbc.sql("select status, edrpou, fund_name, bank_detail from funds").query().singleRow();
        assertThat(row.get("status")).isEqualTo("PENDING_APPROVAL");
        assertThat(row.get("edrpou")).isEqualTo("33333333");
        assertThat(row.get("fund_name")).isEqualTo("Виправлена назва");
        assertThat(row.get("bank_detail")).isEqualTo("UA213223130000026007233566001");
    }

    @Test
    void resubmissionIsRefusedForADuplicateCodeAndForFundsThatWereNotRejected() throws Exception {
        fund("44444444", "APPROVED");

        mvc.perform(resubmit("44444444")).andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("form", "edrpou", "duplicate"));
        assertThat(jdbc.sql("select status from funds where id = ?").param(fundId).query(String.class).single())
                .isEqualTo("REJECTED");

        jdbc.sql("update funds set status = 'APPROVED' where id = ?").param(fundId).update();
        mvc.perform(resubmit("55555555")).andExpect(flash().attributeExists("error"));
        assertThat(jdbc.sql("select edrpou from funds where id = ?").param(fundId).query(String.class).single())
                .isEqualTo("11111111");
    }

    @Test
    void anotherFundsRepresentativeCannotResubmit() throws Exception {
        long other = fund("66666666", "APPROVED");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Інша', 'Особа', 'other@fund.test', '+380501112233', 'hash', ?)""").param(other).update();

        mvc.perform(post("/funds/{id}/resubmit", fundId).with(user("FUND_REPRESENTATIVE:other@fund.test")
                        .roles("FUND_REPRESENTATIVE")).with(csrf())
                        .param("fundName", "X").param("edrpou", "77777777").param("bankDetail", "UA00")
                        .param("registeredAddress", "K").param("phoneNumber", "+380441234567")
                        .param("corpEmail", "a@b.org").param("website", "https://b.org"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.sql("select edrpou from funds where id = ?").param(fundId).query(String.class).single())
                .isEqualTo("11111111");
    }

    @Test
    void representativeAddsAColleagueWhoMustConfirmTheEmail() throws Exception {
        approve();
        mvc.perform(get("/team/representatives").with(rep)).andExpect(status().isOk())
                .andExpect(content().string(containsString("rep@fund.test")));

        mvc.perform(post("/team/representatives").with(rep).with(csrf())
                        .param("firstName", "Петро").param("lastName", "Іваненко")
                        .param("email", "Colleague@Fund.test").param("phone", "+380671112233")
                        .param("password", "StrongPass1"))
                .andExpect(redirectedUrl("/team/representatives"));

        var colleague = jdbc.sql("select * from fund_representatives where email = 'colleague@fund.test'").query().singleRow();
        assertThat(colleague.get("fund_id")).isEqualTo(fundId);
        assertThat(colleague.get("email_verified")).isEqualTo(false);
        assertThat(passwordEncoder.matches("StrongPass1", (String) colleague.get("password_hash"))).isTrue();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.sql(
                "select count(*) from mailing_recipient where email = 'colleague@fund.test'").query(Long.class).single()).isEqualTo(1));
    }

    @Test
    void colleagueWithATakenEmailOrBadDataIsRejected() throws Exception {
        approve();
        mvc.perform(post("/team/representatives").with(rep).with(csrf())
                        .param("firstName", "Петро").param("lastName", "Іваненко")
                        .param("email", "REP@fund.test").param("phone", "+380671112233").param("password", "StrongPass1"))
                .andExpect(status().isConflict())
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "email.duplicate"));
        mvc.perform(post("/team/representatives").with(rep).with(csrf())
                        .param("firstName", "").param("lastName", "I").param("email", "bad").param("phone", "1").param("password", "x"))
                .andExpect(status().isBadRequest());

        assertThat(jdbc.sql("select count(*) from fund_representatives").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void onlyRepresentativesCanOpenTheColleaguePage() throws Exception {
        mvc.perform(get("/team/representatives").with(user("APPLICANT:a@test.org").roles("APPLICANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/team/representatives").with(user("SYSTEM_ADMIN:admin@test.org").roles("SYSTEM_ADMIN")))
                .andExpect(status().isForbidden());
    }
}
