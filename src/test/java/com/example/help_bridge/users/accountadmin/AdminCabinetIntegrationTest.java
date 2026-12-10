package com.example.help_bridge.users.accountadmin;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AdminCabinetIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private final RequestPostProcessor admin = user("SYSTEM_ADMIN:root@test.org").roles("SYSTEM_ADMIN");
    private long applicantId;
    private long fundId;

    @BeforeEach
    void setUp() {
        jdbc.sql("insert into system_admins (email, password_hash, first_name, last_name) values ('root@test.org', 'h', 'Root', 'Admin')").update();
        applicantId = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name, phone)
                values ('ivan@test.org', ?, 'Іван', 'Петренко', '+380501234567') returning id""")
                .param(passwordEncoder.encode("StrongPass1")).query(Long.class).single();
        fundId = jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд Надія', '11111111', 'UA00', 'K', 'K', '+380501112233', 'f@f.org', 'https://f.org', '{}', 'PENDING_APPROVAL')
                returning id""").query(Long.class).single();
    }

    private String blocked(String table, long id) {
        return String.valueOf(jdbc.sql("select blocked from " + table + " where id = ?").param(id).query(Boolean.class).single());
    }

    @Test
    void adminCabinetShowsWhatIsWaiting() throws Exception {
        mvc.perform(get("/admin").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"pending-funds\">1<")))
                .andExpect(content().string(containsString("id=\"pending-requests\">0<")))
                .andExpect(content().string(containsString("id=\"closed-fundraisers\">0<")))
                .andExpect(content().string(containsString("Фонди на розгляді")));
        mvc.perform(get("/home").with(admin)).andExpect(redirectedUrl("/admin"));
    }

    @Test
    void adminAreaIsClosedToEveryoneElse() throws Exception {
        for (String path : new String[]{"/admin", "/admin/audit", "/admin/accounts"}) {
            mvc.perform(get(path).with(user("APPLICANT:ivan@test.org").roles("APPLICANT"))).andExpect(status().isForbidden());
            mvc.perform(get(path).with(user("FUND_REPRESENTATIVE:rep@test.org").roles("FUND_REPRESENTATIVE"))).andExpect(status().isForbidden());
            mvc.perform(get(path).with(user("VOLUNTEER:v@test.org").roles("VOLUNTEER"))).andExpect(status().isForbidden());
            mvc.perform(get(path)).andExpect(status().is3xxRedirection());
        }
        mvc.perform(post("/admin/accounts/APPLICANT/{id}/block", applicantId)
                .with(user("APPLICANT:ivan@test.org").roles("APPLICANT")).with(csrf())).andExpect(status().isForbidden());
        assertThat(blocked("users", applicantId)).isEqualTo("false");
    }

    @Test
    void blockedApplicantCannotLogInAndCanBeUnblocked() throws Exception {
        mvc.perform(post("/admin/accounts/APPLICANT/{id}/block", applicantId).with(admin).with(csrf()))
                .andExpect(redirectedUrl("/admin/accounts?type=APPLICANT")).andExpect(flash().attributeExists("message"));
        assertThat(blocked("users", applicantId)).isEqualTo("true");

        mvc.perform(post("/login").with(csrf()).param("username", "APPLICANT:ivan@test.org").param("password", "StrongPass1"))
                .andExpect(redirectedUrl("/login?disabled"));

        mvc.perform(post("/admin/accounts/APPLICANT/{id}/unblock", applicantId).with(admin).with(csrf()))
                .andExpect(redirectedUrl("/admin/accounts?type=APPLICANT"));
        mvc.perform(post("/login").with(csrf()).param("username", "APPLICANT:ivan@test.org").param("password", "StrongPass1"))
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void blockEndsTheSessionOfAPersonWhoIsAlreadySignedIn() throws Exception {
        var signedIn = user("APPLICANT:ivan@test.org").roles("APPLICANT");
        mvc.perform(get("/profile").with(signedIn)).andExpect(status().isOk());

        mvc.perform(post("/admin/accounts/APPLICANT/{id}/block", applicantId).with(admin).with(csrf()));

        mvc.perform(get("/profile").with(signedIn)).andExpect(redirectedUrl("/login?disabled"));
    }

    @Test
    void blockedVolunteerAndRepresentativeCannotUseTheApi() throws Exception {
        jdbc.sql("""
                insert into volunteers (fund_id, first_name, last_name, email, phone, status, password_hash)
                values (?, 'Вера', 'Т', 'vera@test.org', '+380671112233', 'ACTIVE', ?)""")
                .params(fundId, passwordEncoder.encode("StrongPass1")).update();
        long volunteerId = jdbc.sql("select id from volunteers").query(Long.class).single();

        mvc.perform(post("/admin/accounts/VOLUNTEER/{id}/block", volunteerId).with(admin).with(csrf()));

        assertThat(blocked("volunteers", volunteerId)).isEqualTo("true");
        mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"accountType\":\"VOLUNTEER\",\"email\":\"vera@test.org\",\"password\":\"StrongPass1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountListsAreSearchable() throws Exception {
        mvc.perform(get("/admin/accounts").with(admin).param("type", "APPLICANT").param("q", "петренко"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("ivan@test.org")));
        mvc.perform(get("/admin/accounts").with(admin).param("type", "APPLICANT").param("q", "nobody"))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("ivan@test.org"))));
        mvc.perform(get("/admin/accounts").with(admin).param("type", "VOLUNTEER")).andExpect(status().isOk());
        mvc.perform(get("/admin/accounts").with(admin).param("type", "SYSTEM_ADMIN")).andExpect(status().isOk());
    }

    @Test
    void applicantWithoutRequestsCanBeDeletedButOneWithRequestsCannot() throws Exception {
        mvc.perform(get("/admin/accounts/APPLICANT/{id}/delete", applicantId).with(admin)).andExpect(status().isOk());

        long other = jdbc.sql("""
                insert into users (email, password_hash, first_name, last_name) values ('has@test.org', 'h', 'A', 'B') returning id""")
                .query(Long.class).single();
        jdbc.sql("""
                insert into requests (version, assistance_type_code, amount, deadline, situation_description, need_description,
                                      institution_name, application_number, data_processing_consent, created_at, status, user_id)
                values (0, 'MEDICAL', 100, '2099-01-01', 'С', 'П', 'Л', 'N-1', true, now(), 'NEW', ?)""").param(other).update();

        mvc.perform(post("/admin/accounts/APPLICANT/{id}/delete", other).with(admin).with(csrf()))
                .andExpect(flash().attributeExists("error"));
        assertThat(jdbc.sql("select count(*) from users where id = ?").param(other).query(Long.class).single()).isEqualTo(1);

        mvc.perform(post("/admin/accounts/APPLICANT/{id}/delete", applicantId).with(admin).with(csrf()))
                .andExpect(flash().attributeExists("message"));
        assertThat(jdbc.sql("select count(*) from users where id = ?").param(applicantId).query(Long.class).single()).isZero();
    }

    @Test
    void fundQueueListsPendingFirstAndFiltersByStatusAndText() throws Exception {
        jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Аааа Схвалений', '22222222', 'UA00', 'K', 'K', '+380501112233', 'g@g.org', 'https://g.org', '{}', 'APPROVED')""").update();

        var all = mvc.perform(get("/funds").with(admin)).andExpect(status().isOk()).andReturn();
        var names = ((java.util.List<com.example.help_bridge.fundraising.fund.dto.response.FundResponse>)
                all.getModelAndView().getModel().get("funds")).stream().map(f -> f.fundName()).toList();
        assertThat(names).containsExactly("Фонд Надія", "Аааа Схвалений");

        mvc.perform(get("/funds").with(admin).param("status", "APPROVED")).andExpect(model().attribute("funds", org.hamcrest.Matchers.hasSize(1)));
        mvc.perform(get("/funds").with(admin).param("q", "22222222")).andExpect(model().attribute("funds", org.hamcrest.Matchers.hasSize(1)));
        mvc.perform(get("/funds").with(admin)).andExpect(model().attribute("pendingCount", 1L));
    }

    @Test
    void auditLogShowsRecordsAndFiltersThem() throws Exception {
        jdbc.sql("""
                insert into audit_log (action, username, method_name, occurred_at, successful, exception_type, exception_message)
                values ('REQUEST_CREATED', 'APPLICANT:ivan@test.org', 'RequestServiceImpl.createRequest', now(), true, null, null),
                       ('FUND_DELETED', 'SYSTEM_ADMIN:root@test.org', 'FundServiceImpl.deleteFundById', now(), false, 'X', 'boom')""").update();

        mvc.perform(get("/admin/audit").with(admin)).andExpect(status().isOk())
                .andExpect(model().attribute("totalCount", 2L))
                .andExpect(content().string(containsString("REQUEST_CREATED")));
        mvc.perform(get("/admin/audit").with(admin).param("failedOnly", "true"))
                .andExpect(model().attribute("totalCount", 1L))
                .andExpect(content().string(containsString("boom")));
        mvc.perform(get("/admin/audit").with(admin).param("action", "REQUEST_CREATED"))
                .andExpect(model().attribute("totalCount", 1L));
        mvc.perform(get("/admin/audit").with(admin).param("username", "ROOT"))
                .andExpect(model().attribute("totalCount", 1L));
    }
}
