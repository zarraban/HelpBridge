package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class FundReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcClient jdbc;

    private long fund(String edrpou) {
        return jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд ' || ?, ?, 'UA00', 'Київ', 'Київ', '+380501112233', 'f@f.org', 'https://f.org', '{}', 'APPROVED')
                returning id""").params(edrpou, edrpou).query(Long.class).single();
    }

    private long volunteer(long fundId, String first, String email) {
        return jdbc.sql("""
                insert into volunteers (fund_id, first_name, last_name, email, phone, status, password_hash)
                values (?, ?, 'Тестовий', ?, '+380671112233', 'ACTIVE', 'hash') returning id""")
                .params(fundId, first, email).query(Long.class).single();
    }

    private long closedFundraiser(long fundId, long applicantId, String number, long volunteerId, LocalDateTime when) {
        long requestId = jdbc.sql("""
                insert into requests (version, assistance_type_code, amount, deadline, situation_description,
                                      need_description, institution_name, application_number,
                                      data_processing_consent, created_at, status, user_id, fund_id)
                values (0, 'MEDICAL', ?, ?, 'С', 'П', 'Лікарня', ?, true, ?, 'CLOSED', ?, ?) returning id""")
                .params(new BigDecimal("1000.00"), LocalDate.now().plusMonths(1), number, when, applicantId, fundId)
                .query(Long.class).single();
        long fundraiserId = jdbc.sql("""
                insert into fundraiser (request_id, status, created_at, closed_at)
                values (?, 'CLOSED', ?, ?) returning id""").params(requestId, when, when).query(Long.class).single();
        jdbc.sql("""
                insert into fundraiser_assignment (fundraiser_id, volunteer_id, status, assigned_at, finished_at)
                values (?, ?, 'COMPLETED', ?, ?)""").params(fundraiserId, volunteerId, when, when).update();
        return fundraiserId;
    }

    @Test
    void representativeSeesClosedCountAndRankingForOwnFundOnly() throws Exception {
        long fundId = fund("11111111");
        long otherFundId = fund("22222222");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@report.test', '+380501112233', 'hash', ?)""").param(fundId).update();
        long applicant = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values ('a@report.test', 'hash', 'A', 'B') returning id""").query(Long.class).single();
        long best = volunteer(fundId, "Найкращий", "best@report.test");
        long second = volunteer(fundId, "Другий", "second@report.test");
        volunteer(fundId, "Новачок", "new@report.test");
        long foreign = volunteer(otherFundId, "Чужий", "foreign@report.test");

        LocalDateTime now = LocalDateTime.now();
        closedFundraiser(fundId, applicant, "N1", best, now);
        closedFundraiser(fundId, applicant, "N2", best, now);
        closedFundraiser(fundId, applicant, "N3", second, now);
        closedFundraiser(fundId, applicant, "OLD", best, now.minusYears(1));
        closedFundraiser(otherFundId, applicant, "N4", foreign, now);

        var rep = user("FUND_REPRESENTATIVE:rep@report.test").roles("FUND_REPRESENTATIVE");
        MvcResult result = mockMvc.perform(get("/funds/{id}/report", fundId).with(rep)
                        .param("show", "true")
                        .param("from", LocalDate.now().minusDays(7).toString())
                        .param("to", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("report"))
                .andReturn();

        var report = (FundReportResponse) result.getModelAndView().getModel().get("report");
        assertThat(report.closedFundraisersCount()).isEqualTo(3);
        assertThat(report.ranking()).extracting(FundReportResponse.VolunteerRank::name)
                .containsExactly("Найкращий Тестовий", "Другий Тестовий", "Новачок Тестовий");
        assertThat(report.ranking()).extracting(FundReportResponse.VolunteerRank::closedFundraisersCount)
                .containsExactly(2L, 1L, 0L);
        assertThat(report.ranking()).extracting(FundReportResponse.VolunteerRank::place).containsExactly(1, 2, 3);

        mockMvc.perform(get("/funds/{id}/report", otherFundId).with(rep)
                        .param("show", "true").param("from", LocalDate.now().toString()).param("to", LocalDate.now().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/report").with(rep)).andExpect(redirectedUrl("/funds/" + fundId + "/report"));
    }

    @Test
    void removedVolunteerKeepsHisNameInHistoryAndRankingMarkedInactive() throws Exception {
        long fundId = fund("44444444");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@report.test', '+380501112233', 'hash', ?)""").param(fundId).update();
        long applicant = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values ('a@report.test', 'hash', 'A', 'B') returning id""").query(Long.class).single();
        long active = volunteer(fundId, "Діючий", "active@report.test");
        long removed = volunteer(fundId, "Звільнений", "removed@report.test");
        long closedByRemoved = closedFundraiser(fundId, applicant, "R1", removed, LocalDateTime.now());
        closedFundraiser(fundId, applicant, "R2", active, LocalDateTime.now());
        jdbc.sql("update volunteers set status = 'INACTIVE' where id = ?").param(removed).update();
        // Removed volunteer with nothing closed in the period does not clutter the ranking.
        long removedIdle = volunteer(fundId, "Давно", "idle@report.test");
        jdbc.sql("update volunteers set status = 'INACTIVE' where id = ?").param(removedIdle).update();

        var rep = user("FUND_REPRESENTATIVE:rep@report.test").roles("FUND_REPRESENTATIVE");
        var result = mockMvc.perform(get("/funds/{id}/report", fundId).with(rep).param("show", "true")
                        .param("from", LocalDate.now().minusDays(1).toString()).param("to", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("(неактивний)")))
                .andReturn();
        var report = (FundReportResponse) result.getModelAndView().getModel().get("report");
        assertThat(report.ranking()).extracting(FundReportResponse.VolunteerRank::name)
                .containsExactlyInAnyOrder("Діючий Тестовий", "Звільнений Тестовий");
        assertThat(report.ranking()).filteredOn(r -> !r.active()).hasSize(1);

        mockMvc.perform(get("/fundraisers/{id}", closedByRemoved).with(rep))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Звільнений Тестовий (неактивний)")));
    }

    @Test
    void representativeOpensTheReportOfOneVolunteerOfTheirFund() throws Exception {
        long fundId = fund("55555555");
        long otherFund = fund("66666666");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@report.test', '+380501112233', 'hash', ?)""").param(fundId).update();
        long applicant = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name)
                values ('a@report.test', 'hash', 'A', 'B') returning id""").query(Long.class).single();
        long mine = volunteer(fundId, "Мій", "mine@report.test");
        long foreign = volunteer(otherFund, "Чужий", "foreign2@report.test");
        long closed = closedFundraiser(fundId, applicant, "V1", mine, LocalDateTime.now());
        closedFundraiser(fundId, applicant, "V2", mine, LocalDateTime.now().minusYears(1));

        var rep = user("FUND_REPRESENTATIVE:rep@report.test").roles("FUND_REPRESENTATIVE");
        String from = LocalDate.now().minusDays(3).toString();
        String to = LocalDate.now().toString();

        var result = mockMvc.perform(get("/funds/{f}/report/volunteers/{v}", fundId, mine).with(rep)
                        .param("from", from).param("to", to))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Мій Тестовий")))
                .andReturn();
        var report = (VolunteerReportResponse) result.getModelAndView().getModel().get("report");
        assertThat(report.closedFundraisersCount()).isEqualTo(1);
        assertThat(report.closed()).extracting(VolunteerReportResponse.ClosedFundraiser::fundraiserId).containsExactly(closed);

        mockMvc.perform(get("/funds/{f}/report/volunteers/{v}", fundId, foreign).with(rep)
                        .param("from", from).param("to", to))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/funds/{f}/report/volunteers/{v}", otherFund, foreign).with(rep)
                        .param("from", from).param("to", to))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidPeriodShowsNoReport() throws Exception {
        long fundId = fund("33333333");
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@report.test', '+380501112233', 'hash', ?)""").param(fundId).update();

        mockMvc.perform(get("/funds/{id}/report", fundId)
                        .with(user("FUND_REPRESENTATIVE:rep@report.test").roles("FUND_REPRESENTATIVE"))
                        .param("show", "true").param("from", LocalDate.now().toString())
                        .param("to", LocalDate.now().minusDays(3).toString()))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("report"));
    }
}
