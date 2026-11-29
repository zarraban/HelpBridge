package com.example.help_bridge.fundraising.request;

import com.example.help_bridge.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The institution contact and extra information of a request, and the named report among the evidence. */
@IntegrationTest
class RequestContactAndReportIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;

    private final RequestPostProcessor applicant = user("APPLICANT:owner@test.org").roles("APPLICANT");
    private final RequestPostProcessor vera = user("VOLUNTEER:vera@fund.test").roles("VOLUNTEER");
    private RequestTestData data;
    private long applicantId;

    @BeforeEach
    void setUp() {
        data = new RequestTestData(jdbc);
        applicantId = data.insertUser("owner@test.org");
    }

    private MockHttpServletRequestBuilder create() {
        return post("/requests").with(applicant).with(csrf())
                .param("assistanceType", "MEDICAL").param("amount", "1500")
                .param("deadline", LocalDate.now().plusMonths(1).toString())
                .param("situationDescription", "Потрібне лікування").param("needDescription", "Операція")
                .param("institutionName", "Лікарня №1").param("applicationNumber", "A-1")
                .param("dataProcessingConsent", "true");
    }

    @Test
    void applicantGivesTheInstitutionContactAndExtraInformation() throws Exception {
        mvc.perform(create().param("institutionContact", "info@clinic.org")
                        .param("additionalInfo", "Подія сталася 12.10, номер звернення до ДСНС 55-77"))
                .andExpect(redirectedUrlPattern("/requests/*"));

        var row = jdbc.sql("select institution_contact, additional_info from requests").query().singleRow();
        assertThat(row.get("institution_contact")).isEqualTo("info@clinic.org");
        assertThat(row.get("additional_info")).isEqualTo("Подія сталася 12.10, номер звернення до ДСНС 55-77");
        long id = jdbc.sql("select id from requests").query(Long.class).single();
        mvc.perform(get("/requests/{id}", id).with(applicant)).andExpect(status().isOk())
                .andExpect(content().string(containsString("info@clinic.org")))
                .andExpect(content().string(containsString("номер звернення до ДСНС 55-77")));
    }

    @Test
    void phoneIsAnAcceptableInstitutionContactAndExtraInformationIsOptional() throws Exception {
        mvc.perform(create().param("institutionContact", "+380 44 123-45-67"))
                .andExpect(redirectedUrlPattern("/requests/*"));
        assertThat(jdbc.sql("select additional_info from requests").query().singleRow().get("additional_info")).isNull();
    }

    @Test
    void contactIsRequiredAndMustBeAnEmailOrAPhone() throws Exception {
        mvc.perform(create()).andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "institutionContact"));
        mvc.perform(create().param("institutionContact", "просто назва"))
                .andExpect(model().attributeHasFieldErrors("form", "institutionContact"));
        assertThat(data.count("requests")).isZero();
    }

    @Test
    void apiRequiresTheContactToo() throws Exception {
        String body = """
                {"userId":%d,"assistanceType":"MEDICAL","amount":100,"deadline":"2099-01-01","situationDescription":"s",
                 "needDescription":"n","institutionName":"i","applicationNumber":"a","dataProcessingConsent":true%s}""";
        mvc.perform(post("/api/v1/requests").with(applicant).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(applicantId, ""))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/requests").with(applicant).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(applicantId, ",\"institutionContact\":\"info@clinic.org\"")))
                .andExpect(status().isCreated());
    }

    // ---- the report as evidence ----

    private long fundraiserWorkedByVera() {
        long fund = data.insertFund("33333333", "APPROVED");
        long volunteer = jdbc.sql("""
                insert into volunteers (fund_id, first_name, last_name, email, phone, status, password_hash)
                values (?, 'Вера', 'Т', 'vera@fund.test', '+380671112233', 'ACTIVE', 'hash') returning id""")
                .param(fund).query(Long.class).single();
        long request = data.insertRequest(applicantId, "IN_PROGRESS", fund);
        long fundraiser = jdbc.sql("insert into fundraiser (request_id, status, created_at) values (?, 'IN_PROGRESS', now()) returning id")
                .param(request).query(Long.class).single();
        jdbc.sql("insert into fundraiser_assignment (fundraiser_id, volunteer_id, status, assigned_at) values (?, ?, 'ACTIVE', now())")
                .params(fundraiser, volunteer).update();
        return fundraiser;
    }

    @Test
    void volunteerAddsANamedReportWithADescriptionAndALink() throws Exception {
        long fundraiser = fundraiserWorkedByVera();
        mvc.perform(post("/my/fundraisers/{id}/evidences", fundraiser).with(vera).with(csrf())
                        .param("reportTitle", "Звіт про витрати на лікування")
                        .param("reportDescription", "За 1–15 жовтня: ліки та оплата операції")
                        .param("reportUrl", "https://drive.google.com/file/d/abc123/view"))
                .andExpect(status().is3xxRedirection());

        var row = jdbc.sql("select report_title, report_description, report_url, attachment_url from evidences").query().singleRow();
        assertThat(row.get("report_title")).isEqualTo("Звіт про витрати на лікування");
        assertThat(row.get("report_description")).isEqualTo("За 1–15 жовтня: ліки та оплата операції");
        assertThat(row.get("report_url")).isEqualTo("https://drive.google.com/file/d/abc123/view");
        assertThat(row.get("attachment_url")).isNull();

        mvc.perform(get("/my/fundraisers/{id}", fundraiser).with(vera)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Звіт: Звіт про витрати на лікування")))
                .andExpect(content().string(containsString("За 1–15 жовтня")))
                .andExpect(content().string(containsString("https://drive.google.com/file/d/abc123/view")));
        // The applicant reads the same report.
        mvc.perform(get("/requests/{id}", jdbc.sql("select request_id from fundraiser").query(Long.class).single()).with(applicant))
                .andExpect(content().string(containsString("Звіт про витрати на лікування")))
                .andExpect(content().string(containsString("https://drive.google.com/file/d/abc123/view")));
    }

    @Test
    void reportNeedsATitleAndASafeLink() throws Exception {
        long fundraiser = fundraiserWorkedByVera();

        mvc.perform(post("/my/fundraisers/{id}/evidences", fundraiser).with(vera).with(csrf())
                        .param("reportUrl", "https://drive.google.com/file/d/abc123/view"))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrorCode("form", "reportTitle", "evidence.reportTitle"));
        mvc.perform(post("/my/fundraisers/{id}/evidences", fundraiser).with(vera).with(csrf())
                        .param("reportTitle", "Звіт").param("reportUrl", "javascript:alert(1)"))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrorCode("form", "reportUrl", "evidence.reportUrl"));
        mvc.perform(post("/my/fundraisers/{id}/evidences", fundraiser).with(vera).with(csrf()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Заповніть хоча б одне поле")));

        assertThat(data.count("evidences")).isZero();
    }

    @Test
    void reportAloneIsEnoughAndALinkToADocumentIsNotTreatedAsAPhoto() throws Exception {
        long fundraiser = fundraiserWorkedByVera();
        mvc.perform(post("/my/fundraisers/{id}/evidences", fundraiser).with(vera).with(csrf())
                        .param("reportTitle", "Підсумковий звіт"))
                .andExpect(status().is3xxRedirection());
        assertThat(data.count("evidences")).isEqualTo(1);
        mvc.perform(get("/my/fundraisers/{id}/evidences/new", fundraiser).with(vera)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Назва звіту")))
                .andExpect(content().string(not(containsString("Тільки фото"))));
    }
}
