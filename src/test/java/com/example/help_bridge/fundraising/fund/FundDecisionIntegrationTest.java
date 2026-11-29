package com.example.help_bridge.fundraising.fund;

import com.example.help_bridge.fundraising.fund.dto.request.FundStatusUpdateRequest;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.service.FundService;
import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class FundDecisionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private FundService funds;

    private long insertFund() {
        return jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд Надія', '55555555', 'UA00', 'Київ', 'Київ', '+380501112233', 'corp@nadia.org',
                        'https://nadia.org', '{}', 'PENDING_APPROVAL') returning id""")
                .query(Long.class).single();
    }

    private long insertAdmin() {
        return jdbc.sql("""
                insert into system_admins (email, password_hash, first_name, last_name)
                values ('admin@decision.test', 'hash', 'Test', 'Admin') returning id""")
                .query(Long.class).single();
    }

    @Test
    void rejectedFund_showsAdminsExplanationToItsRepresentativeAndQueuesAnEmail() throws Exception {
        long fundId = insertFund();
        long adminId = insertAdmin();
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@nadia.org', '+380501112233', 'hash', ?)""").param(fundId).update();

        funds.updateFundStatus(fundId, new FundStatusUpdateRequest(FundStatus.REJECTED, adminId, "Реквізити не підтверджено"));

        var rep = user("FUND_REPRESENTATIVE:rep@nadia.org").roles("FUND_REPRESENTATIVE");
        mockMvc.perform(get("/funds/{id}", fundId).with(rep))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("відхилив заявку на реєстрацію фонду")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Реквізити не підтверджено")));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(jdbc.sql("select count(*) from mailing_recipient where email = 'rep@nadia.org'")
                    .query(Long.class).single()).isEqualTo(1);
            assertThat(jdbc.sql("select count(*) from mailing_recipient where email = 'corp@nadia.org'")
                    .query(Long.class).single()).isEqualTo(1);
        });
    }

    @Test
    void pendingFund_showsWaitingNotice() throws Exception {
        long fundId = insertFund();
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@nadia.org', '+380501112233', 'hash', ?)""").param(fundId).update();

        mockMvc.perform(get("/funds/{id}", fundId).with(user("FUND_REPRESENTATIVE:rep@nadia.org").roles("FUND_REPRESENTATIVE")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Адміністратор перевіряє дані вручну")));
    }
}
