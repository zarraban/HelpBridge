package com.example.help_bridge.fundraising.fundraiser.web;

import com.example.help_bridge.common.config.SecurityConfiguration;
import com.example.help_bridge.common.security.service.*;
import com.example.help_bridge.common.web.LoginController;
import com.example.help_bridge.fundraising.fundraiser.dto.response.*;
import com.example.help_bridge.fundraising.fundraiser.entity.*;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.service.*;
import com.example.help_bridge.fundraising.request.entity.*;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.users.volunteer.entity.*;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({VolunteerWorkspaceWebController.class, VolunteerAssignmentActionWebController.class, VolunteerEvidenceWebController.class, LoginController.class})
@Import({SecurityConfiguration.class, VolunteerWorkspaceService.class, VolunteerAccessPolicy.class})
class VolunteerWorkspaceWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean EvidenceService evidenceService;
    @MockitoBean FundraiserService fundraisers;
    @MockitoBean FundraiserAssignmentService assignments;
    @MockitoBean RequestRepository requests;
    @MockitoBean VolunteerRepository volunteers;
    @MockitoBean RequestAccessPolicy identity;
    @MockitoBean AuthenticationManager authenticationManager;
    @MockitoBean UserDetailsService userDetailsService;
    @MockitoBean JwtService jwtService;
    @MockitoBean JwtValidatorService jwtValidatorService;
    @MockitoBean AuthenticationEntryPoint entryPoint;
    @MockitoBean AccessDeniedHandler deniedHandler;
    final LocalDateTime now = LocalDateTime.of(2026, 11, 13, 10, 0);

    Volunteer activeVolunteer() {
        var volunteer = new Volunteer(); volunteer.setId(5L); volunteer.setStatus(VolunteerStatus.ACTIVE);
        when(volunteers.findByEmail("vera@test.org")).thenReturn(java.util.Optional.of(volunteer));
        return volunteer;
    }
    FundraiserAssignmentResponse assignment(Long id, AssignmentStatus status) {
        return new FundraiserAssignmentResponse(id, 5L, status, now, status == AssignmentStatus.ACTIVE ? null : now,
                status == AssignmentStatus.RETURNED ? "Не можу продовжити" : null,
                10L, "Збір №10", FundraiserStatus.IN_PROGRESS, status == AssignmentStatus.COMPLETED ? "Доставлено <script>alert(1)</script>" : null);
    }
    void fundraiser(FundraiserStatus status) {
        when(fundraisers.getFundraiserById(10L)).thenReturn(new FundraiserResponse(10L, 20L, status, now, null, List.of()));
    }
    @Test void emptyListsAndMenuRender() throws Exception {
        activeVolunteer();
        mvc.perform(get("/my/assignments").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Активних призначень поки немає")))
                .andExpect(content().string(containsString("Завершених або повернутих")))
                .andExpect(content().string(containsString("aria-current=\"page\">Мої призначення")));
    }
    @Test void currentIdentityControlsListAndResultsAreGroupedAndSorted() throws Exception {
        activeVolunteer();
        var older = assignment(30L, AssignmentStatus.ACTIVE);
        var newer = assignment(31L, AssignmentStatus.ACTIVE);
        var completed = assignment(32L, AssignmentStatus.COMPLETED);
        var returned = assignment(33L, AssignmentStatus.RETURNED);
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(older, newer, completed, returned));
        mvc.perform(get("/my/assignments?volunteerId=99").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(model().attribute("activeAssignments", List.of(newer, older)))
                .andExpect(model().attribute("pastAssignments", List.of(returned, completed)))
                .andExpect(content().string(containsString("/my/fundraisers/10")))
                .andExpect(content().string(containsString("Не можу продовжити")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")));
        verify(assignments, never()).getVolunteerAssignments(99L);
    }
    @Test void assignedFundraiserShowsTheWholeRequestAndOwnHistory() throws Exception {
        activeVolunteer();
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(assignment(30L, AssignmentStatus.ACTIVE)));
        fundraiser(FundraiserStatus.IN_PROGRESS);
        var request = new Request(new User("Ірина", "Заявниця", "irina@applicant.test", "+380501234567", "hash"),
                new AssistanceType("MEDICAL", "Лікування", 1), BigDecimal.TEN, LocalDate.of(2027, 1, 1),
                "Ситуація заявника: потрібна операція", "Доставити допомогу", "Клініка", "DOC-12345", true);
        when(requests.findById(20L)).thenReturn(java.util.Optional.of(request));
        mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Доставити допомогу")))
                .andExpect(content().string(containsString("Лікування")))
                .andExpect(content().string(containsString("01.01.2027")))
                // The assigned volunteer reads the whole request and can reach the applicant.
                .andExpect(content().string(containsString("Ірина Заявниця")))
                .andExpect(content().string(containsString("+380501234567")))
                .andExpect(content().string(containsString("irina@applicant.test")))
                .andExpect(content().string(containsString("Ситуація заявника: потрібна операція")))
                .andExpect(content().string(containsString("DOC-12345")))
                .andExpect(content().string(not(containsString("/requests/"))))
                .andExpect(content().string(not(containsString("Закрити збір"))))
                .andExpect(content().string(not(containsString("Призначити волонтера"))));
        verify(assignments, never()).getFundraiserAssignments(any());
    }
    @Test void unassignedFundraiserIsDeniedBeforeReadingFundraiserOrRequest() throws Exception {
        activeVolunteer();
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(assignment(30L, AssignmentStatus.ACTIVE)));
        mvc.perform(get("/my/fundraisers/99").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).accept("text/html"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fundraisers, requests);
    }
    @Test void inactiveVolunteerCannotReadListOrDetails() throws Exception {
        activeVolunteer().setStatus(VolunteerStatus.INACTIVE);
        for (String path : List.of("/my/assignments", "/my/fundraisers/10")) {
            mvc.perform(get(path).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).accept("text/html"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(assignments, fundraisers, requests);
    }
    @Test void historicalAssignmentCanReadClosedFundraiserWithMissingRequest() throws Exception {
        activeVolunteer();
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(assignment(30L, AssignmentStatus.COMPLETED)));
        fundraiser(FundraiserStatus.CLOSED);
        mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Закритий")))
                .andExpect(content().string(containsString("Інформація про пов’язану заявку зараз недоступна")))
                .andExpect(content().string(containsString("Завершено")));
    }
    @Test void missingAssignedFundraiserRenders404() throws Exception {
        activeVolunteer();
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(assignment(30L, AssignmentStatus.ACTIVE)));
        when(fundraisers.getFundraiserById(10L)).thenThrow(new FundraiserNotFoundException("missing"));
        mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).accept("text/html"))
                .andExpect(status().isNotFound()).andExpect(view().name("error/404"));
    }
    @Test void guestsAndOtherRolesCannotOpenWorkspace() throws Exception {
        for (String path : List.of("/my/assignments", "/my/fundraisers/10")) {
            mvc.perform(get(path)).andExpect(redirectedUrl("/login"));
            for (String role : List.of("APPLICANT", "FUND_REPRESENTATIVE", "SYSTEM_ADMIN", "DONOR")) {
                mvc.perform(get(path).with(user("other").roles(role)).accept("text/html"))
                        .andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(assignments, fundraisers, requests, volunteers);
    }
    @Test void volunteerHomeLinksToAssignments() throws Exception {
        mvc.perform(get("/home").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("href=\"/my/assignments\"")))
                .andExpect(content().string(not(containsString("Розділи ваших призначень"))));
    }
    void ownAssignment(AssignmentStatus status) {
        activeVolunteer();
        when(assignments.getVolunteerAssignments(5L)).thenReturn(List.of(assignment(30L, status)));
    }
    @Test void activeAssignmentHasActionLinksAndBothFormsRender() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        mvc.perform(get("/my/assignments").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(content().string(containsString("/my/assignments/30/complete")))
                .andExpect(content().string(containsString("/my/assignments/30/return")));
        mvc.perform(get("/my/assignments/30/complete").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"closingComment\"")))
                .andExpect(content().string(containsString("завершення закриває збір і пов’язану заявку")));
        mvc.perform(get("/my/assignments/30/return").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"returnReason\"")))
                .andExpect(content().string(containsString("name=\"shortfallAmount\"")));
    }
    @Test void validCompletionAndReturnPassCommentsAndRedirectToUpdatedList() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        mvc.perform(post("/my/assignments/30/complete").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("closingComment", "Допомогу доставлено"))
                .andExpect(redirectedUrl("/my/assignments")).andExpect(flash().attributeExists("message"));
        verify(assignments).completeAssignment(30L, new com.example.help_bridge.fundraising.fundraiser.dto.request.CompleteAssignmentRequest("Допомогу доставлено"));
        mvc.perform(post("/my/assignments/30/return").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("returnReason", "Не можу продовжити"))
                .andExpect(redirectedUrl("/my/assignments")).andExpect(flash().attributeExists("message"));
        verify(assignments).returnAssignment(30L, new com.example.help_bridge.fundraising.fundraiser.dto.request.ReturnAssignmentRequest("Не можу продовжити"));
    }
    @Test void invalidCommentsAreRejectedAndTextIsRetained() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        for (String action : List.of("complete", "return")) {
            String field = action.equals("complete") ? "closingComment" : "returnReason";
            for (String comment : List.of("", "   ", "abc", "я".repeat(501))) {
                mvc.perform(post("/my/assignments/30/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                                .param(field, comment))
                        .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", field))
                        .andExpect(content().string(containsString(comment)));
            }
        }
        verify(assignments, never()).completeAssignment(any(), any());
        verify(assignments, never()).returnAssignment(any(), any());
    }
    @Test void nonActiveAssignmentsHideActionsAndRejectRepeatedPosts() throws Exception {
        for (AssignmentStatus state : List.of(AssignmentStatus.COMPLETED, AssignmentStatus.RETURNED)) {
            ownAssignment(state);
            mvc.perform(get("/my/assignments").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                    .andExpect(content().string(not(containsString("/my/assignments/30/complete"))))
                    .andExpect(content().string(not(containsString("/my/assignments/30/return"))));
            for (String action : List.of("complete", "return")) {
                mvc.perform(get("/my/assignments/30/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                        .andExpect(status().isConflict()).andExpect(model().attribute("actionable", false));
                mvc.perform(post("/my/assignments/30/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                                .param("closingComment", "Допомогу доставлено").param("returnReason", "Не можу продовжити"))
                        .andExpect(status().isConflict()).andExpect(model().attribute("actionable", false));
            }
        }
        verify(assignments, never()).completeAssignment(any(), any());
        verify(assignments, never()).returnAssignment(any(), any());
    }
    @Test void staleFormConflictPreservesCommentAndDisablesSubmission() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        when(assignments.completeAssignment(any(), any())).thenThrow(new com.example.help_bridge.fundraising.fundraiser.exception.InvalidAssignmentStateException("changed"));
        mvc.perform(post("/my/assignments/30/complete").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("closingComment", "Допомогу доставлено"))
                .andExpect(status().isConflict()).andExpect(model().attribute("actionable", false))
                .andExpect(content().string(containsString("Допомогу доставлено")))
                .andExpect(content().string(not(containsString("Підтвердити завершення</button>"))));
    }
    @Test void missingAssignmentDuringSaveExplainsFailure() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        when(assignments.returnAssignment(any(), any())).thenThrow(new com.example.help_bridge.fundraising.fundraiser.exception.AssignmentNotFoundException("gone"));
        mvc.perform(post("/my/assignments/30/return").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("returnReason", "Не можу продовжити"))
                .andExpect(redirectedUrl("/my/assignments")).andExpect(flash().attributeExists("error"));
    }
    @Test void foreignAssignmentActionsAreDeniedBeforeMutation() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        for (String action : List.of("complete", "return")) {
            mvc.perform(get("/my/assignments/99/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).accept("text/html"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/my/assignments/99/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf()).accept("text/html")
                            .param("closingComment", "Допомогу доставлено").param("returnReason", "Не можу продовжити"))
                    .andExpect(status().isForbidden());
        }
        verify(assignments, never()).completeAssignment(any(), any());
        verify(assignments, never()).returnAssignment(any(), any());
    }
    @Test void actionPostsRequireVolunteerRoleAndCsrf() throws Exception {
        for (String action : List.of("complete", "return")) {
            for (String role : List.of("FUND_REPRESENTATIVE", "SYSTEM_ADMIN", "DONOR", "APPLICANT")) {
                mvc.perform(post("/my/assignments/30/" + action).with(user("other").roles(role)).with(csrf()).accept("text/html"))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(post("/my/assignments/30/" + action).with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                    .andExpect(redirectedUrl("/login?expired"));
        }
        verifyNoInteractions(assignments, volunteers);
    }

    @Test void activeAssignmentOffersEvidenceFormAndSuccessfulSaveRedirectsToEvidenceList() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        fundraiser(FundraiserStatus.IN_PROGRESS);
        mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(content().string(containsString("/my/fundraisers/10/evidences/new")));
        mvc.perform(get("/my/fundraisers/10/evidences/new").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"attachmentUrl\"")));
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("receiptNumber", " RCPT-1 ").param("attachmentUrl", " https://files.test/proof.jpg ").param("recipientFeedback", " Отримано "))
                .andExpect(redirectedUrl("/my/fundraisers/10#evidences")).andExpect(flash().attributeExists("message"));
        verify(evidenceService).addEvidenceToFundraiser(10L, new com.example.help_bridge.fundraising.fundraiser.dto.request.AddEvidenceRequest("RCPT-1", "Отримано", "https://files.test/proof.jpg"));
    }
    @Test void evidenceRequiresAtLeastOneFieldAndValidLengthsAndSafeUrl() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        fundraiser(FundraiserStatus.IN_PROGRESS);
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("receiptNumber", "   ").param("recipientFeedback", " "))
                .andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"))
                .andExpect(content().string(containsString("Заповніть хоча б одне поле")));
        for (String url : List.of("javascript:alert(1)", "https://user:password@files.test/proof.jpg", "/relative.jpg", "not-a-url")) {
            mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                            .param("attachmentUrl", url).param("recipientFeedback", "Дані залишаються"))
                    .andExpect(model().attributeHasFieldErrors("form", "attachmentUrl"))
                    .andExpect(content().string(containsString("Дані залишаються")));
        }
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("receiptNumber", "1234").param("recipientFeedback", "я".repeat(1001)))
                .andExpect(model().attributeHasFieldErrors("form", "receiptNumber", "recipientFeedback"));
        verifyNoInteractions(evidenceService);
    }
    @Test void evidenceCanContainFeedbackOnlyAndEmptyOptionalFieldsAreNull() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        fundraiser(FundraiserStatus.IN_PROGRESS);
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("receiptNumber", "").param("attachmentUrl", "").param("recipientFeedback", "я".repeat(1000)))
                .andExpect(redirectedUrl("/my/fundraisers/10#evidences"));
        verify(evidenceService).addEvidenceToFundraiser(10L, new com.example.help_bridge.fundraising.fundraiser.dto.request.AddEvidenceRequest(null, "я".repeat(1000), null));
    }
    @Test void invalidEvidenceStrategyRetainsValuesAndExplainsFormats() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        fundraiser(FundraiserStatus.IN_PROGRESS);
        when(evidenceService.addEvidenceToFundraiser(any(), any())).thenThrow(new com.example.help_bridge.fundraising.fundraiser.exception.InvalidEvidenceException("not an image"));
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf())
                        .param("attachmentUrl", "https://files.test/proof.pdf"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("https://files.test/proof.pdf")))
                .andExpect(content().string(containsString(".jpg, .jpeg або .png")));
    }
    @Test void historicalAssignmentsAndClosedFundraisersCannotAddEvidence() throws Exception {
        for (AssignmentStatus status : List.of(AssignmentStatus.COMPLETED, AssignmentStatus.RETURNED, AssignmentStatus.ACTIVE)) {
            ownAssignment(status);
            fundraiser(status == AssignmentStatus.ACTIVE ? FundraiserStatus.CLOSED : FundraiserStatus.IN_PROGRESS);
            mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                    .andExpect(content().string(not(containsString("/my/fundraisers/10/evidences/new"))));
            mvc.perform(get("/my/fundraisers/10/evidences/new").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                    .andExpect(status().isConflict()).andExpect(model().attribute("canAddEvidence", false));
            mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf()).param("receiptNumber", "RCPT-1"))
                    .andExpect(status().isConflict()).andExpect(model().attribute("canAddEvidence", false));
        }
        verifyNoInteractions(evidenceService);
    }
    @Test void closingFundraiserDuringSaveRetainsEvidenceDataAndDisablesButton() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        fundraiser(FundraiserStatus.IN_PROGRESS);
        when(evidenceService.addEvidenceToFundraiser(any(), any())).thenThrow(new com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException("closed"));
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf()).param("receiptNumber", "RCPT-1"))
                .andExpect(status().isConflict()).andExpect(model().attribute("canAddEvidence", false))
                .andExpect(content().string(containsString("RCPT-1")));
    }
    @Test void evidenceForeignFundRoleAndCsrfAreProtected() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        mvc.perform(get("/my/fundraisers/99/evidences/new").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).accept("text/html"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/my/fundraisers/99/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")).with(csrf()).accept("text/html").param("receiptNumber", "RCPT-1"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/my/fundraisers/10/evidences/new")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/my/fundraisers/10/evidences").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(redirectedUrl("/login?expired"));
        for (String role : List.of("FUND_REPRESENTATIVE", "SYSTEM_ADMIN", "APPLICANT", "DONOR")) {
            mvc.perform(post("/my/fundraisers/10/evidences").with(user("other").roles(role)).with(csrf()).accept("text/html"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(evidenceService, fundraisers);
    }
    @Test void savedEvidenceIsRenderedWithSafeLinksAndEscapedFeedback() throws Exception {
        ownAssignment(AssignmentStatus.ACTIVE);
        when(fundraisers.getFundraiserById(10L)).thenReturn(new FundraiserResponse(10L, null, FundraiserStatus.IN_PROGRESS, now, null,
                List.of(new EvidenceResponse(1L, 10L, "RCPT-1", "<script>alert(1)</script>", "https://files.test/proof.jpg", now),
                        new EvidenceResponse(2L, 10L, null, "Відгук", "javascript:alert(1)", now))));
        mvc.perform(get("/my/fundraisers/10").with(user("VOLUNTEER:vera@test.org").roles("VOLUNTEER")))
                .andExpect(content().string(containsString("RCPT-1")))
                .andExpect(content().string(containsString("href=\"https://files.test/proof.jpg\"")))
                .andExpect(content().string(containsString("rel=\"noopener noreferrer\"")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("href=\"javascript:"))));
    }

}
