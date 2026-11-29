package com.example.help_bridge.users.auth;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** One address means one account: a fund's work e-mail can never also be an applicant (and vice versa). */
@IntegrationTest
class OneEmailOneAccountIntegrationTest {

    private static final org.springframework.test.web.servlet.request.RequestPostProcessor ADMIN =
            user("SYSTEM_ADMIN:root@test.org").roles("SYSTEM_ADMIN");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcClient jdbc;

    private long fund() {
        return jdbc.sql("""
                insert into funds (fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, social_media_urls, status)
                values ('Фонд', '99999999', 'UA00', 'Київ', 'Київ', '+380501112233', 'f@f.org', 'https://f.org', '{}', 'APPROVED')
                returning id""").query(Long.class).single();
    }

    private void applicant(String email) {
        jdbc.sql("insert into users (email, password_hash, first_name, last_name) values (?, 'hash', 'Ivan', 'P')")
                .param(email).update();
    }

    @Test
    void adminCannotCreateAnotherAdminWithAnApplicantsAddress() throws Exception {
        applicant("shared@fund.org");

        mockMvc.perform(post("/api/system-admins").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Shared@Fund.org\",\"password\":\"StrongPass1\",\"firstName\":\"Ad\",\"lastName\":\"Min\"}"))
                .andExpect(status().isConflict());

        assertThat(jdbc.sql("select count(*) from system_admins").query(Long.class).single()).isZero();
    }

    @Test
    void representativeCannotBeCreatedOrMovedOntoAnotherRolesAddress() throws Exception {
        long fundId = fund();
        applicant("taken@test.org");

        mockMvc.perform(post("/api/fund-representatives").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Олена\",\"lastName\":\"Коваль\",\"email\":\"taken@test.org\","
                                + "\"phone\":\"+380501112233\",\"password\":\"StrongPass1\",\"fundId\":" + fundId + "}"))
                .andExpect(status().isConflict());

        long repId = jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'rep@test.org', '+380501112233', 'hash', ?) returning id""")
                .param(fundId).query(Long.class).single();
        mockMvc.perform(put("/api/fund-representatives/{id}", repId).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Олена\",\"lastName\":\"Коваль\",\"email\":\"TAKEN@test.org\",\"phone\":\"+380501112233\"}"))
                .andExpect(status().isConflict());

        assertThat(jdbc.sql("select email from fund_representatives").query(String.class).single()).isEqualTo("rep@test.org");
    }

    @Test
    void volunteerCannotBeAddedWithAnotherRolesAddressButCanKeepOwnOnUpdate() throws Exception {
        long fundId = fund();
        jdbc.sql("""
                insert into fund_representatives (first_name, last_name, email, phone, password_hash, fund_id)
                values ('Олена', 'Коваль', 'boss@fund.org', '+380501112233', 'hash', ?)""").param(fundId).update();
        var rep = user("FUND_REPRESENTATIVE:boss@fund.org").roles("FUND_REPRESENTATIVE");
        applicant("applicant@test.org");

        mockMvc.perform(post("/funds/{fundId}/volunteers", fundId).with(rep).with(csrf())
                        .param("firstName", "Ivan").param("lastName", "Petrenko").param("email", "Applicant@test.org")
                        .param("phone", "+380671112233").param("password", "StrongPass1"))
                .andExpect(status().isConflict());
        assertThat(jdbc.sql("select count(*) from volunteers").query(Long.class).single()).isZero();

        mockMvc.perform(post("/funds/{fundId}/volunteers", fundId).with(rep).with(csrf())
                        .param("firstName", "Ivan").param("lastName", "Petrenko").param("email", "own@test.org")
                        .param("phone", "+380671112233").param("password", "StrongPass1"))
                .andExpect(status().is3xxRedirection());
        long volunteerId = jdbc.sql("select id from volunteers").query(Long.class).single();

        mockMvc.perform(post("/funds/{fundId}/volunteers/{id}", fundId, volunteerId).with(rep).with(csrf())
                        .param("firstName", "Ivan").param("lastName", "Changed").param("email", "own@test.org")
                        .param("phone", "+380671112233"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.sql("select last_name from volunteers").query(String.class).single()).isEqualTo("Changed");
    }
}
