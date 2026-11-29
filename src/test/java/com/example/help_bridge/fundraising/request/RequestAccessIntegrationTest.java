package com.example.help_bridge.fundraising.request;

import com.example.help_bridge.fundraising.request.entity.*;
import com.example.help_bridge.fundraising.request.dto.request.RequestDto.*;
import com.example.help_bridge.fundraising.request.dto.request.RequestDocumentDto.CreateDocumentRequest;
import com.example.help_bridge.fundraising.request.exception.*;
import com.example.help_bridge.fundraising.request.repository.*;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.fundraising.request.service.*;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.jpa.show-sql=false", "logging.level.root=WARN"})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class RequestAccessIntegrationTest {
    @Autowired UserRepository users;
    @Autowired RequestRepository requests;
    @Autowired RequestDocumentRepository documentRepository;
    @Autowired AssistanceTypeRepository types;
    @Autowired FundRepository funds;
    @Autowired FundRepresentativeRepository representatives;
    @Autowired RequestService service;
    @Autowired com.example.help_bridge.fundraising.request.service.RequestBookingService booking;
    @Autowired com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository fundraisers;
    @Autowired RequestDocumentService documents;
    @Autowired RequestAccessPolicy access;
    @Autowired MockMvc mvc;
    private User owner;
    private User other;
    private Request own;
    private Request foreign;

    @BeforeEach
    void seed() {
        owner = users.save(new User("Owner", "Test", "owner@access.test", "+380509998877", "hash"));
        other = users.save(new User("Other", "Test", "other@access.test", "hash"));
        own = requests.save(request(owner));
        foreign = requests.save(request(other));
        login("APPLICANT", owner.getEmail());
    }

    @AfterEach
    void clearAuthentication() { SecurityContextHolder.clearContext(); }

    private void login(String role, String email) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                role + ":" + email, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private Request request(User user) {
        return new Request(user, types.findById("MEDICAL").orElseThrow(), BigDecimal.TEN,
                LocalDate.now().plusDays(10), "Situation", "Need", "Access Clinic", "DOC", true);
    }

    private CreateRequestRequest create(Long id) {
        return new CreateRequestRequest(id, "MEDICAL", BigDecimal.TEN, LocalDate.now().plusDays(10),
                "Situation", "Need", "Access Clinic", "DOC", true);
    }

    private UpdateRequestRequest update() {
        return new UpdateRequestRequest("MEDICAL", BigDecimal.ONE, LocalDate.now().plusDays(20),
                "Updated", "Need", "Access Clinic", "DOC");
    }

    private CreateDocumentRequest document() { return new CreateDocumentRequest("Proof", "https://files.test/proof.pdf"); }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder editRequest(Long id) {
        return post("/requests/{id}", id)
                .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .param("assistanceType", "MEDICAL").param("amount", "1250.50")
                .param("deadline", LocalDate.now().plusDays(30).toString())
                .param("situationDescription", "Updated situation").param("needDescription", "Updated need")
                .param("institutionName", "New clinic").param("institutionContact", "contact@test.org").param("applicationNumber", "DOC-2");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder documentPost(String suffix) {
        return post("/requests/" + own.getId() + "/documents" + suffix)
                .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .param("fileName", "Updated proof").param("fileUrl", "https://files.test/updated.pdf");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = RequestStatus.class, names = {"CLOSED", "REJECTED"})
    void terminalRequestsRemainReadableButCannotBeEditedOrDeleted(RequestStatus status) throws Exception {
        if (status == RequestStatus.REJECTED) own.reject();
        else {
            own.approve();
            own.transitionTo(RequestStatus.IN_PROGRESS);
            own.transitionTo(RequestStatus.CLOSED);
        }
        mvc.perform(get("/requests/" + own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Редагувати</a>"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Видалити</a>"))));
        mvc.perform(editRequest(own.getId())).andExpect(status().isConflict());
        mvc.perform(post("/requests/" + own.getId() + "/delete").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("Видалення не виконано")));
        assertThat(requests.existsById(own.getId())).isTrue();
    }

    @Test
    void documentApiCannotModifyADocumentUnderAnotherParent() throws Exception {
        var proof = documents.addDocument(own.getId(), document());
        var secondOwn = requests.save(request(owner));
        String path = "/api/v1/requests/" + secondOwn.getId() + "/documents/" + proof.id();
        mvc.perform(put(path).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"Wrong parent\",\"fileUrl\":\"https://files.test/proof.pdf\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isNotFound());
        assertThat(documentRepository.findById(proof.id()).orElseThrow().getFileName()).isEqualTo("Proof");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"100000000000000000", "1.001"})
    void amountsOutsideDatabasePrecisionShowValidationErrors(String amount) throws Exception {
        mvc.perform(editRequest(own.getId()).with(request -> { request.setParameter("amount", amount); return request; }))
                .andExpect(status().isOk()).andExpect(view().name("requests/edit-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Сума може містити")));
        mvc.perform(post("/requests").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("assistanceType", "MEDICAL").param("amount", amount)
                        .param("deadline", LocalDate.now().plusDays(10).toString()).param("situationDescription", "Situation")
                        .param("needDescription", "Need").param("institutionName", "Clinic").param("institutionContact", "contact@test.org").param("applicationNumber", "DOC")
                        .param("dataProcessingConsent", "true"))
                .andExpect(status().isOk()).andExpect(view().name("requests/create-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Сума може містити")));
        String body = "{\"assistanceType\":\"MEDICAL\",\"amount\":" + amount
                + ",\"deadline\":\"" + LocalDate.now().plusDays(10)
                + "\",\"situationDescription\":\"Situation\",\"needDescription\":\"Need\",\"institutionName\":\"Clinic\", \"institutionContact\":\"contact@test.org\",\"applicationNumber\":\"DOC\"}";
        mvc.perform(put("/api/v1/requests/" + own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertThat(own.getAmount()).isEqualByComparingTo(BigDecimal.TEN);
    }

    private Fund bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus status) {
        var fund = new Fund("Фонд допомоги", "76543210", "UA00", "Kyiv", "Kyiv",
                "+380501112233", "booking@access.test", "https://fund.test", Map.of());
        fund.setStatus(status);
        fund = funds.saveAndFlush(fund);
        representatives.saveAndFlush(new FundRepresentative("Rep", "Test", "booking-rep@access.test",
                "+380501112233", "hash", fund));
        return fund;
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor bookingRep() {
        return user("FUND_REPRESENTATIVE:booking-rep@access.test").roles("FUND_REPRESENTATIVE");
    }

    @Test
    void applicantPhoneIsVisibleOnlyToTheFundThatBookedTheRequest() throws Exception {
        var fund = bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        own.approve();
        requests.saveAndFlush(own);
        String page = "/requests/" + own.getId();
        mvc.perform(get(page).with(bookingRep())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("+380509998877"))));
        own.book(fund);
        requests.saveAndFlush(own);
        mvc.perform(get(page).with(bookingRep())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("+380509998877")));
    }

    @Test
    void fundConfirmsBookingAndSeesRequestInProgress() throws Exception {
        var fund = bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        own.approve();
        requests.saveAndFlush(own);
        String base = "/requests/" + own.getId();
        mvc.perform(get(base).with(bookingRep())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Взяти в роботу")));
        mvc.perform(get(base + "/book").with(bookingRep())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Фонд допомоги")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Так, взяти в роботу")));
        assertThat(own.getStatus()).isEqualTo(RequestStatus.NEW);
        mvc.perform(post(base + "/book").with(bookingRep())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("fundId", "999999"))
                .andExpect(redirectedUrl(base)).andExpect(flash().attributeExists("message"));
        assertThat(own.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        mvc.perform(get(base + "/book").with(bookingRep()))
                .andExpect(redirectedUrl(base)).andExpect(flash().attributeExists("message"));
        assertThat(own.getFund().getId()).isEqualTo(fund.getId());
        assertThat(fundraisers.existsByRequestId(own.getId())).isTrue();
        mvc.perform(get(base).with(bookingRep())).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ваш фонд узяв заявку в роботу.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Взяти в роботу</a>"))));
        mvc.perform(post(base + "/book").with(bookingRep())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("error"));
        assertThat(fundraisers.findAll().stream().filter(f -> own.getId().equals(f.getRequestId())).count()).isEqualTo(1);
    }

    @Test
    void staleBookingConfirmationReturnsToPoolWithoutOpeningForeignRequest() throws Exception {
        bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        var otherFund = funds.saveAndFlush(new Fund("Other fund", "76543211", "UA00", "Kyiv", "Kyiv",
                "+380501112233", "other-booking@access.test", "https://other.test", Map.of()));
        own.approve();
        own.book(otherFund);
        requests.saveAndFlush(own);
        mvc.perform(get("/requests/" + own.getId() + "/book").with(bookingRep()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/requests/" + own.getId() + "/book").with(bookingRep())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("error"));
        assertThat(own.getFund().getId()).isEqualTo(otherFund.getId());
    }

    @Test
    void deletedRequestBookingReturnsToPoolForGetAndPost() throws Exception {
        bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        Long id = own.getId();
        requests.delete(own);
        requests.flush();
        mvc.perform(get("/requests/" + id + "/book").with(bookingRep()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/requests/" + id + "/book").with(bookingRep())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests")).andExpect(flash().attributeExists("error"));
    }

    @Test
    void apiCannotBookForAnotherFundAndUnapprovedFundCannotBook() throws Exception {
        var fund = bookingFund(com.example.help_bridge.fundraising.fund.entity.FundStatus.PENDING_APPROVAL);
        own.approve();
        requests.saveAndFlush(own);
        // A fund that is not approved yet only follows its own application: every other page sends it back there.
        String ownFundPage = "/funds/" + fund.getId();
        mvc.perform(get("/requests/" + own.getId()).with(bookingRep())).andExpect(redirectedUrl(ownFundPage));
        mvc.perform(get("/requests/" + own.getId() + "/book").with(bookingRep())).andExpect(redirectedUrl(ownFundPage));
        mvc.perform(post("/api/v1/requests/" + own.getId() + "/fundraiser").with(bookingRep())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"fundId\":999999}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/requests/" + own.getId() + "/book").with(bookingRep())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl(ownFundPage));
        assertThat(own.getStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(own.getFund()).isNull();
        fund.setStatus(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        funds.saveAndFlush(fund);
        mvc.perform(post("/api/v1/requests/" + own.getId() + "/fundraiser").with(bookingRep())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"fundId\":" + fund.getId() + "}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void adminSeesDocumentsAndReviewActionsOnDetails() throws Exception {
        own.addDocument(new RequestDocument("Medical proof", "https://files.test/proof.pdf"));
        requests.saveAndFlush(own);
        var page = mvc.perform(get("/requests/" + own.getId()).with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("Рішення щодо заявки", "Підтвердити заявку", "Відхилити заявку",
                "Medical proof", "https://files.test/proof.pdf", "name=\"fromDetails\"", "name=\"_csrf\"");
        var queue = mvc.perform(get("/requests").with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(queue).contains("Перевірити заявку та документи").doesNotContain("name=\"approved\"");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void decisionFromDetailsUpdatesStatusAndRemovesReviewActions(boolean approved) throws Exception {
        var result = mvc.perform(post("/requests/" + own.getId() + "/review")
                        .with(user("admin").roles("SYSTEM_ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("approved", Boolean.toString(approved)).param("fromDetails", "true"))
                .andExpect(redirectedUrl("/requests/" + own.getId()))
                .andExpect(flash().attributeExists("message")).andReturn();
        assertThat(own.getStatus()).isEqualTo(approved ? RequestStatus.NEW : RequestStatus.REJECTED);
        var page = mvc.perform(get("/requests/" + own.getId())
                        .session((org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false))
                        .with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains(approved ? "Заявку підтверджено" : "Заявку відхилено")
                .doesNotContain("id=\"review\"", "Підтвердити заявку");
        mvc.perform(post("/requests/" + own.getId() + "/review").with(user("admin").roles("SYSTEM_ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("approved", Boolean.toString(!approved)).param("fromDetails", "true"))
                .andExpect(redirectedUrl("/requests/" + own.getId())).andExpect(flash().attributeExists("error"));
        assertThat(own.getStatus()).isEqualTo(approved ? RequestStatus.NEW : RequestStatus.REJECTED);
    }

    @Test
    void rejectionConfirmationDoesNotChangeStateAndRejectsStaleRequest() throws Exception {
        mvc.perform(get("/requests/" + own.getId() + "/reject").with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk()).andExpect(view().name("requests/reject-confirmation"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Так, відхилити заявку")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Скасувати")));
        assertThat(own.getStatus()).isEqualTo(RequestStatus.PENDING_VERIFICATION);
        own.approve();
        mvc.perform(get("/requests/" + own.getId() + "/reject").with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isConflict());
    }

    @Test
    void applicantCannotReviewEvenOwnRequest() throws Exception {
        var applicant = user("APPLICANT:" + owner.getEmail()).roles("APPLICANT");
        mvc.perform(get("/requests/" + own.getId()).with(applicant)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("id=\"review\""))));
        mvc.perform(get("/requests/" + own.getId() + "/reject").with(applicant)).andExpect(status().isForbidden());
        mvc.perform(post("/requests/" + own.getId() + "/review").with(applicant)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("approved", "true")).andExpect(status().isForbidden());
        assertThat(own.getStatus()).isEqualTo(RequestStatus.PENDING_VERIFICATION);
    }

    @Test
    void reviewReturnsToQueueAndShowsMessageInsideThatSection() throws Exception {
        var result = mvc.perform(post("/requests/{id}/review", own.getId()).with(user("admin").roles("SYSTEM_ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("approved", "true"))
                .andExpect(redirectedUrl("/requests#verification"))
                .andExpect(flash().attribute("messageSection", "verification")).andReturn();
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        var page = mvc.perform(get("/requests").session(session).with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page.indexOf("Заявку підтверджено, вона у спільному пулі.")).isGreaterThan(page.indexOf("id=\"verification\""));
        assertThat(page.split("Заявку підтверджено, вона у спільному пулі.", -1)).hasSize(2);
    }

    @Test
    void documentFormsCreateUpdateAndConfirmDeletion() throws Exception {
        String base = "/requests/" + own.getId() + "/documents";
        mvc.perform(get(base + "/new").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk()).andExpect(view().name("requests/document-form"));
        mvc.perform(documentPost(""))
                .andExpect(redirectedUrl("/requests/" + own.getId() + "#documents"));
        var document = documentRepository.findByRequestId(own.getId()).getFirst();
        mvc.perform(get(base + "/" + document.getId() + "/edit").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Updated proof\"")));
        mvc.perform(documentPost("/" + document.getId()).with(request -> {
            request.setParameter("fileName", "  New title  "); return request;
        })).andExpect(redirectedUrl("/requests/" + own.getId() + "#documents"));
        assertThat(documentRepository.findById(document.getId()).orElseThrow().getFileName()).isEqualTo("New title");
        mvc.perform(get(base + "/" + document.getId() + "/delete").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk()).andExpect(view().name("requests/document-delete"));
        assertThat(documentRepository.existsById(document.getId())).isTrue();
        mvc.perform(documentPost("/" + document.getId() + "/delete"))
                .andExpect(redirectedUrl("/requests/" + own.getId() + "#documents"));
        requests.flush();
        assertThat(documentRepository.existsById(document.getId())).isFalse();
        mvc.perform(documentPost("/" + document.getId() + "/delete"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("уже видалено")));
    }

    @Test
    void documentFormsRejectUnsafeUrlsAndPreserveValues() throws Exception {
        for (String url : List.of("javascript:alert(1)", "//files.test/proof.pdf", "file:///private/proof.pdf", "https://user:password@files.test/proof.pdf")) {
            mvc.perform(documentPost("").with(request -> { request.setParameter("fileUrl", url); return request; }))
                    .andExpect(status().isOk()).andExpect(view().name("requests/document-form"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Updated proof\"")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-invalid=\"true\"")));
        }
        mvc.perform(documentPost("").with(request -> { request.setParameter("fileName", " "); return request; }))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "fileName"));
        assertThat(documentRepository.findByRequestId(own.getId())).isEmpty();
    }

    @Test
    void documentFormsProtectParentOwnershipRolesAndCsrf() throws Exception {
        var proof = documents.addDocument(own.getId(), document());
        var secondOwn = requests.save(request(owner));
        String otherPath = "/requests/" + foreign.getId() + "/documents";
        mvc.perform(post(otherPath).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("fileName", "Proof").param("fileUrl", "https://files.test/proof.pdf")
                        .accept(org.springframework.http.MediaType.TEXT_HTML))
                .andExpect(status().isForbidden());
        mvc.perform(get("/requests/" + secondOwn.getId() + "/documents/" + proof.id() + "/edit")
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isNotFound());
        mvc.perform(documentPost("").with(user("representative").roles("FUND_REPRESENTATIVE")))
                .andExpect(status().isForbidden());
        mvc.perform(documentPost("").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        mvc.perform(post(otherPath).with(user("admin").roles("SYSTEM_ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .param("fileName", "Admin proof").param("fileUrl", "https://files.test/proof.pdf"))
                .andExpect(status().is3xxRedirection());
        assertThat(documentRepository.findByRequestId(foreign.getId())).hasSize(1);
    }

    @Test
    void reviewedRequestBlocksDocumentFormsAndPreservesSubmittedData() throws Exception {
        var proof = documents.addDocument(own.getId(), document());
        own.approve();
        mvc.perform(documentPost(""))
                .andExpect(status().isConflict()).andExpect(view().name("requests/document-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Updated proof\"")));
        mvc.perform(documentPost("/" + proof.id())).andExpect(status().isConflict());
        mvc.perform(documentPost("/" + proof.id() + "/delete"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("Стан заявки змінився")));
        assertThat(documentRepository.existsById(proof.id())).isTrue();
        mvc.perform(get("/requests/" + own.getId() + "/documents/new")
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isConflict());
        mvc.perform(get("/requests/" + own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Додати документ</a>"))));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = RequestStatus.class, names = {"PENDING_VERIFICATION", "NEW"})
    void confirmationDoesNotDeleteAndPostDeletesRequestWithDocuments(RequestStatus status) throws Exception {
        var document = documents.addDocument(own.getId(), document());
        if (status == RequestStatus.NEW) own.approve();
        requests.saveAndFlush(own);
        mvc.perform(get("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk()).andExpect(view().name("requests/delete-confirmation"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Access Clinic")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("без можливості відновлення")));
        assertThat(requests.existsById(own.getId())).isTrue();
        mvc.perform(post("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"))
                .andExpect(flash().attribute("message", org.hamcrest.Matchers.containsString("видалено")));
        requests.flush();
        assertThat(requests.existsById(own.getId())).isFalse();
        assertThat(documentRepository.existsById(document.id())).isFalse();
        mvc.perform(post("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("вже видалено")));
    }

    @Test
    void deletionProtectsOwnershipAndCsrfAndAllowsAdmin() throws Exception {
        mvc.perform(get("/requests/{id}/delete", foreign.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .accept(org.springframework.http.MediaType.TEXT_HTML)).andExpect(status().isForbidden());
        mvc.perform(post("/requests/{id}/delete", foreign.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .accept(org.springframework.http.MediaType.TEXT_HTML)).andExpect(status().isForbidden());
        mvc.perform(post("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        assertThat(requests.existsById(own.getId())).isTrue();
        assertThat(requests.existsById(foreign.getId())).isTrue();
        mvc.perform(post("/requests/{id}/delete", foreign.getId()).with(user("admin").roles("SYSTEM_ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"));
        assertThat(requests.existsById(foreign.getId())).isFalse();
    }

    @Test
    void changedStatusAndRepeatedDeletionReturnHelpfulMessages() throws Exception {
        own.approve();
        own.transitionTo(RequestStatus.IN_PROGRESS);
        mvc.perform(get("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isConflict());
        mvc.perform(post("/requests/{id}/delete", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("Стан заявки змінився")));
        assertThat(requests.existsById(own.getId())).isTrue();
        mvc.perform(post("/requests/999999/delete").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/requests"))
                .andExpect(flash().attribute("error", org.hamcrest.Matchers.containsString("вже видалено")));
        mvc.perform(get("/requests/{id}", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Видалити</a>"))));
    }

    @Test
    void editFormLoadsExistingDataAndSavesBackToDetails() throws Exception {
        mvc.perform(get("/requests/{id}/edit", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk()).andExpect(view().name("requests/edit-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Access Clinic\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Situation")));
        mvc.perform(editRequest(own.getId()))
                .andExpect(redirectedUrl("/requests/" + own.getId()))
                .andExpect(flash().attribute("message", "Зміни до заявки збережено."));
        assertThat(requests.findById(own.getId()).orElseThrow().getInstitutionName()).isEqualTo("New clinic");
        assertThat(own.getRequester().getId()).isEqualTo(owner.getId());
        assertThat(own.getStatus()).isEqualTo(RequestStatus.PENDING_VERIFICATION);
        mvc.perform(get("/requests/{id}", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Редагувати")));
    }

    @Test
    void editingPreservesOtherDescriptionAndInvalidValues() throws Exception {
        own.updateDetails(types.findById("OTHER").orElseThrow(), BigDecimal.TEN, LocalDate.now().plusDays(10),
                "Situation", "[Інше: Обладнання] Генератор", "Clinic", "DOC");
        mvc.perform(get("/requests/{id}/edit", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Обладнання\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Генератор</textarea>")));
        mvc.perform(editRequest(own.getId()).with(request -> {
                    request.setParameter("assistanceType", "OTHER");
                    request.setParameter("otherAssistanceType", "Ліки");
                    request.setParameter("needDescription", "Доставка");
                    return request;
                }))
                .andExpect(status().is3xxRedirection());
        assertThat(own.getNeedDescription()).isEqualTo("[Інше: Ліки] Доставка");
        mvc.perform(editRequest(own.getId())).andExpect(status().is3xxRedirection());
        assertThat(own.getNeedDescription()).isEqualTo("Updated need");
        mvc.perform(editRequest(own.getId()).with(request -> { request.setParameter("amount", "-1"); return request; }))
                .andExpect(status().isOk()).andExpect(view().name("requests/edit-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"-1\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"New clinic\"")));
    }

    @Test
    void changedStatusKeepsSubmittedValuesButPreventsSaving() throws Exception {
        own.approve();
        mvc.perform(editRequest(own.getId()))
                .andExpect(status().isConflict()).andExpect(view().name("requests/edit-form"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"New clinic\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Зберегти зміни</button>"))));
        assertThat(own.getInstitutionName()).isEqualTo("Access Clinic");
        mvc.perform(get("/requests/{id}/edit", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isConflict());
        mvc.perform(get("/requests/{id}", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(">Редагувати</a>"))));
    }

    @Test
    void foreignEditsAreForbiddenAndAdminCanEditPendingRequests() throws Exception {
        mvc.perform(editRequest(foreign.getId()).accept(org.springframework.http.MediaType.TEXT_HTML))
                .andExpect(status().isForbidden());
        mvc.perform(get("/requests/{id}/edit", foreign.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT"))
                        .accept(org.springframework.http.MediaType.TEXT_HTML))
                .andExpect(status().isForbidden());
        mvc.perform(editRequest(foreign.getId()).with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(redirectedUrl("/requests/" + foreign.getId()));
        assertThat(foreign.getInstitutionName()).isEqualTo("New clinic");
        mvc.perform(editRequest(own.getId())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void detailsRenderFullRequestAndOnlySafeDocumentLinks() throws Exception {
        own.addDocument(new RequestDocument("Медичний висновок", "https://files.test/proof.pdf"));
        own.addDocument(new RequestDocument("Некоректне посилання", "javascript:alert(1)"));
        own.addDocument(new RequestDocument("Неповна адреса", "https://"));
        requests.saveAndFlush(own);
        mvc.perform(get("/requests/{id}", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk()).andExpect(view().name("requests/details"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Situation")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Access Clinic")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"https://files.test/proof.pdf\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("rel=\"noopener noreferrer\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Посилання недоступне")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("javascript:"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ID заявника"))));
        mvc.perform(get("/requests/{id}", own.getId()).with(user("admin").roles("SYSTEM_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ID заявника")));
        mvc.perform(get("/requests").with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/requests/" + own.getId() + "\"")));
    }

    @Test
    void detailLinksCannotBypassOwnershipAndMissingRecordsShow404() throws Exception {
        mvc.perform(get("/requests/{id}", foreign.getId()).accept(org.springframework.http.MediaType.TEXT_HTML)
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isForbidden()).andExpect(view().name("error/403"));
        mvc.perform(get("/requests/{id}", own.getId()).accept(org.springframework.http.MediaType.TEXT_HTML)
                        .with(user("volunteer").roles("VOLUNTEER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/requests/999999").accept(org.springframework.http.MediaType.TEXT_HTML)
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isNotFound()).andExpect(view().name("error/404"));
        mvc.perform(get("/requests/{id}", own.getId()).with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ще не додано документів")));
    }

    @Test
    void applicantCannotReadOrChangeForeignRequestsOrSpoofAuthor() {
        assertThat(service.getRequestById(own.getId()).requesterId()).isEqualTo(owner.getId());
        assertThatThrownBy(() -> service.getRequestById(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createRequest(create(other.getId()))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.updateRequest(foreign.getId(), update())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteRequest(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getRequestsByUser(other.getId())).isInstanceOf(AccessDeniedException.class);
        assertThat(service.getAllRequests(null)).extracting(RequestResponse::id).containsExactly(own.getId());
        assertThat(service.searchByInstitution("Access Clinic")).extracting(RequestResponse::id).containsExactly(own.getId());
        assertThat(service.createRequest(create(owner.getId())).requesterId()).isEqualTo(owner.getId());
    }

    @Test
    void documentsRespectOwnershipParentAndPendingStatus() {
        var proof = documents.addDocument(own.getId(), document());
        var secondOwn = requests.save(request(owner));
        assertThatThrownBy(() -> documents.getDocument(secondOwn.getId(), proof.id())).isInstanceOf(RequestDocumentNotFoundException.class);
        assertThatThrownBy(() -> documents.getDocuments(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> documents.addDocument(foreign.getId(), document())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> documents.updateDocument(foreign.getId(), proof.id(), document())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> documents.deleteDocument(foreign.getId(), proof.id())).isInstanceOf(AccessDeniedException.class);
        assertThat(documents.updateDocument(own.getId(), proof.id(), document()).id()).isEqualTo(proof.id());
        own.approve();
        assertThat(documents.getDocuments(own.getId())).hasSize(1);
        assertThatThrownBy(() -> documents.addDocument(own.getId(), document())).isInstanceOf(InvalidRequestStateException.class);
        assertThatThrownBy(() -> documents.updateDocument(own.getId(), proof.id(), document())).isInstanceOf(InvalidRequestStateException.class);
        assertThatThrownBy(() -> documents.deleteDocument(own.getId(), proof.id())).isInstanceOf(InvalidRequestStateException.class);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = RequestStatus.class, names = "PENDING_VERIFICATION", mode = org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE)
    void allReviewedStatusesLockDocumentsForOwnerAndAdmin(RequestStatus status) {
        var proof = documents.addDocument(own.getId(), document());
        org.springframework.test.util.ReflectionTestUtils.setField(own, "status", status);
        requests.saveAndFlush(own);
        for (String role : List.of("APPLICANT", "SYSTEM_ADMIN")) {
            login(role, owner.getEmail());
            assertThat(access.currentViewer().permissions(service.getRequestById(own.getId())).manageDocuments()).isFalse();
            assertThat(documents.getDocuments(own.getId())).hasSize(1);
            assertThatThrownBy(() -> documents.addDocument(own.getId(), document())).isInstanceOf(InvalidRequestStateException.class);
            assertThatThrownBy(() -> documents.updateDocument(own.getId(), proof.id(), document())).isInstanceOf(InvalidRequestStateException.class);
            assertThatThrownBy(() -> documents.deleteDocument(own.getId(), proof.id())).isInstanceOf(InvalidRequestStateException.class);
        }
    }

    @Test
    void adminCanManageOtherOwnersButCannotBypassStatuses() {
        login("SYSTEM_ADMIN", "admin@test.com");
        service.updateRequest(foreign.getId(), update());
        var proof = documents.addDocument(foreign.getId(), document());
        foreign.approve();
        assertThatThrownBy(() -> service.updateRequest(foreign.getId(), update())).isInstanceOf(InvalidRequestStateException.class);
        assertThatThrownBy(() -> documents.deleteDocument(foreign.getId(), proof.id())).isInstanceOf(InvalidRequestStateException.class);
        service.deleteRequest(own.getId());
        assertThat(requests.existsById(own.getId())).isFalse();
    }

    @Test
    void representativeOnlySeesPoolAndOwnFundRequests() {
        Fund fund = new Fund("Access Fund", "98765432", "UA00", "Kyiv", "Kyiv",
                "+380501112233", "fund@access.test", "https://fund.test", Map.of());
        fund.setStatus(com.example.help_bridge.fundraising.fund.entity.FundStatus.APPROVED);
        fund = funds.save(fund);
        representatives.save(new FundRepresentative("Rep", "Test", "rep@access.test", "+380501112233", "hash", fund));
        var pool = requests.save(request(other));
        pool.approve();
        own.approve();
        own.book(fund);
        var proof = new RequestDocument("Proof", "https://files.test/proof.pdf");
        own.addDocument(proof);
        requests.saveAndFlush(own);
        login("FUND_REPRESENTATIVE", "rep@access.test");
        assertThat(service.getRequestById(own.getId()).id()).isEqualTo(own.getId());
        assertThat(service.getRequestById(pool.getId()).id()).isEqualTo(pool.getId());
        assertThat(documents.getDocuments(own.getId())).hasSize(1);
        assertThatThrownBy(() -> service.getRequestById(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        Fund otherFund = funds.save(new Fund("Other Fund", "98765431", "UA00", "Kyiv", "Kyiv",
                "+380501112234", "otherfund@access.test", "https://otherfund.test", Map.of()));
        foreign.approve();
        foreign.book(otherFund);
        assertThatThrownBy(() -> service.getRequestById(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        assertThat(service.searchByInstitution("Access Clinic")).extracting(RequestResponse::id)
                .containsExactlyInAnyOrder(own.getId(), pool.getId());
        assertThatThrownBy(() -> service.updateRequest(own.getId(), update())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> documents.addDocument(own.getId(), document())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unauthenticatedAndVolunteerServiceCallsAreDenied() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> service.getAllRequests(null)).isInstanceOf(AccessDeniedException.class);
        login("VOLUNTEER", "volunteer@test.com");
        assertThatThrownBy(() -> service.getRequestById(own.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> documents.getDocuments(own.getId())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void permissionsMatchStatusAndApiEnforcesOwnership() throws Exception {
        var viewer = access.currentViewer();
        assertThat(viewer.permissions(own).edit()).isTrue();
        assertThat(viewer.permissions(foreign).view()).isFalse();
        own.approve();
        assertThat(viewer.permissions(own).edit()).isFalse();
        assertThat(viewer.permissions(own).delete()).isTrue();
        own.transitionTo(RequestStatus.IN_PROGRESS);
        assertThat(viewer.permissions(own).delete()).isFalse();
        mvc.perform(get("/api/v1/requests/{id}", foreign.getId())
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/requests/{id}/documents", foreign.getId())
                        .with(user("APPLICANT:" + owner.getEmail()).roles("APPLICANT")))
                .andExpect(status().isForbidden());
    }
}
