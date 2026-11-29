package com.example.help_bridge.fundraising.request;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class RequestReleaseAndProgressIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;

    private RequestTestData data;
    private long applicantId;
    private long fundA;
    private long fundB;
    private final RequestPostProcessor repA = user("FUND_REPRESENTATIVE:rep-a@test.org").roles("FUND_REPRESENTATIVE");
    private final RequestPostProcessor repB = user("FUND_REPRESENTATIVE:rep-b@test.org").roles("FUND_REPRESENTATIVE");
    private final RequestPostProcessor owner = user("APPLICANT:owner@test.org").roles("APPLICANT");
    private final RequestPostProcessor stranger = user("APPLICANT:stranger@test.org").roles("APPLICANT");
    private final RequestPostProcessor admin = user("SYSTEM_ADMIN:admin@test.org").roles("SYSTEM_ADMIN");

    @BeforeEach
    void setUp() {
        data = new RequestTestData(jdbc);
        applicantId = data.insertUser("owner@test.org");
        data.insertUser("stranger@test.org");
        fundA = data.insertFund("11111111", "APPROVED");
        fundB = data.insertFund("22222222", "APPROVED");
        rep("rep-a@test.org", fundA);
        rep("rep-b@test.org", fundB);
    }

    private void rep(String email, long fundId) {
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Rep', 'Test', ?, '+380501112233', 'hash', ?)""").params(email, fundId).update();
    }

    private long fundraiser(long requestId, String status) {
        return jdbc.sql("insert into fundraiser (request_id, status, created_at) values (?, ?, now()) returning id")
                .params(requestId, status).query(Long.class).single();
    }

    private long assignment(long fundraiserId, String status) {
        return jdbc.sql("""
                insert into fundraiser_assignment (fundraiser_id, volunteer_id, status, assigned_at)
                values (?, 1, ?, now()) returning id""").params(fundraiserId, status).query(Long.class).single();
    }

    private String one(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(String.class).single();
    }

    @Test
    void fundGivesTheRequestBackAndAnotherFundTakesItOver() throws Exception {
        long requestId = data.insertRequest(applicantId, "IN_PROGRESS", fundA);
        long fundraiserId = fundraiser(requestId, "IN_PROGRESS");
        long assignmentId = assignment(fundraiserId, "ACTIVE");

        mvc.perform(get("/requests/{id}/release", requestId).with(repA)).andExpect(status().isOk());
        mvc.perform(post("/requests/{id}/release", requestId).with(repA).with(csrf()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("message"));

        assertThat(data.requestStatus(requestId)).isEqualTo("NEW");
        assertThat(data.requestFundId(requestId)).isNull();
        assertThat(one("select status from fundraiser where id = ?", fundraiserId)).isEqualTo("CANCELLED");
        assertThat(one("select status from fundraiser_assignment where id = ?", assignmentId)).isEqualTo("RETURNED");

        mvc.perform(post("/requests/{id}/book", requestId).with(repB).with(csrf()))
                .andExpect(redirectedUrl("/requests/" + requestId));

        assertThat(data.requestFundId(requestId)).isEqualTo(fundB);
        assertThat(one("select status from fundraiser where id = ?", fundraiserId)).isEqualTo("PENDING_ASSIGNMENT");
        assertThat(data.count("fundraiser")).isEqualTo(1);
    }

    @Test
    void requestCannotBeGivenBackOnceEvidenceExists() throws Exception {
        long requestId = data.insertRequest(applicantId, "IN_PROGRESS", fundA);
        long fundraiserId = fundraiser(requestId, "IN_PROGRESS");
        jdbc.sql("insert into evidences (fundraiser_id, receipt_number, created_at) values (?, 'R-1', now())")
                .param(fundraiserId).update();

        mvc.perform(post("/requests/{id}/release", requestId).with(repA).with(csrf()))
                .andExpect(redirectedUrl("/requests/" + requestId)).andExpect(flash().attributeExists("error"));

        assertThat(data.requestStatus(requestId)).isEqualTo("IN_PROGRESS");
        assertThat(data.requestFundId(requestId)).isEqualTo(fundA);
        assertThat(one("select status from fundraiser where id = ?", fundraiserId)).isEqualTo("IN_PROGRESS");
    }

    @Test
    void anotherFundCannotReleaseTheRequest() throws Exception {
        long requestId = data.insertRequest(applicantId, "IN_PROGRESS", fundA);
        fundraiser(requestId, "IN_PROGRESS");

        mvc.perform(post("/requests/{id}/release", requestId).with(repB).with(csrf()))
                .andExpect(flash().attributeExists("error"));

        assertThat(data.requestStatus(requestId)).isEqualTo("IN_PROGRESS");
        assertThat(data.requestFundId(requestId)).isEqualTo(fundA);
    }

    @Test
    void applicantSeesWhyTheRequestWasRejected() throws Exception {
        long requestId = data.insertRequest(applicantId, "PENDING_VERIFICATION");

        mvc.perform(patch("/api/v1/requests/{id}/verification", requestId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":false,\"comment\":\"Номер звернення не знайдено в реєстрі\"}"))
                .andExpect(status().isNoContent());

        assertThat(data.requestStatus(requestId)).isEqualTo("REJECTED");
        mvc.perform(get("/requests/{id}", requestId).with(owner)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Номер звернення не знайдено в реєстрі")));
        mvc.perform(get("/requests/{id}", requestId).with(stranger)).andExpect(status().isForbidden());
    }

    @Test
    void applicantFollowsTheFundraiserAndItsEvidence() throws Exception {
        long requestId = data.insertRequest(applicantId, "IN_PROGRESS", fundA);
        long fundraiserId = fundraiser(requestId, "IN_PROGRESS");
        jdbc.sql("""
                insert into evidences (fundraiser_id, receipt_number, recipient_feedback, created_at)
                values (?, 'RCPT-777', 'Дякуємо, допомогу отримано', now())""").param(fundraiserId).update();

        mvc.perform(get("/requests/{id}", requestId).with(owner)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Хід збору")))
                .andExpect(content().string(containsString("RCPT-777")))
                .andExpect(content().string(containsString("Дякуємо, допомогу отримано")));
        mvc.perform(get("/requests/{id}", requestId).with(stranger)).andExpect(status().isForbidden());
        // Representatives work from the fundraiser page, applicants' progress block is not shown to them.
        mvc.perform(get("/requests/{id}", requestId).with(repA)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Хід збору"))));
    }

    @Test
    void poolCanBeSearchedFilteredAndPaged() throws Exception {
        for (int i = 1; i <= 25; i++) {
            data.insertRequest(applicantId, "NEW");
        }
        long special = data.insertRequest(applicantId, "NEW");
        jdbc.sql("update requests set institution_name = 'Особлива лікарня', assistance_type_code = 'HOUSING' where id = ?")
                .param(special).update();

        mvc.perform(get("/requests").with(repA)).andExpect(status().isOk())
                .andExpect(model().attribute("totalPages", 2))
                .andExpect(model().attribute("totalCount", 26))
                .andExpect(model().attribute("requests", org.hamcrest.Matchers.hasSize(20)));
        mvc.perform(get("/requests").with(repA).param("page", "2")).andExpect(status().isOk())
                .andExpect(model().attribute("requests", org.hamcrest.Matchers.hasSize(6)));
        mvc.perform(get("/requests").with(repA).param("q", "особлива")).andExpect(status().isOk())
                .andExpect(model().attribute("totalCount", 1));
        mvc.perform(get("/requests").with(repA).param("type", "HOUSING")).andExpect(status().isOk())
                .andExpect(model().attribute("totalCount", 1));
        mvc.perform(get("/requests").with(repA).param("type", "SURGERY")).andExpect(status().isOk())
                .andExpect(model().attribute("totalCount", 0));
        assertThat(List.of(fundA, fundB)).doesNotContainNull();
    }
}
