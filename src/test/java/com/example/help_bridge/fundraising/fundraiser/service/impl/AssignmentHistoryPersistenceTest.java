package com.example.help_bridge.fundraising.fundraiser.service.impl;

import com.example.help_bridge.fundraising.fundraiser.dto.request.CompleteAssignmentRequest;
import com.example.help_bridge.fundraising.fundraiser.dto.request.ReturnAssignmentRequest;
import com.example.help_bridge.fundraising.fundraiser.entity.*;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidAssignmentStateException;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;
import com.example.help_bridge.fundraising.fundraiser.spi.VolunteerDirectory;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({FundraiserAssignmentServiceImpl.class, FundraiserCloser.class})
class AssignmentHistoryPersistenceTest {
    @Autowired TestEntityManager em;
    @Autowired FundraiserAssignmentServiceImpl service;
    @MockitoBean FundraiserAccessPolicy access;
    @MockitoBean VolunteerAccessPolicy volunteerAccess;
    @MockitoBean VolunteerDirectory volunteers;

    FundraiserAssignment activeAssignment() {
        var fundraiser = new Fundraiser();
        fundraiser.setStatus(FundraiserStatus.IN_PROGRESS);
        em.persist(fundraiser);
        var assignment = new FundraiserAssignment();
        assignment.setFundraiser(fundraiser);
        assignment.setVolunteerId(5L);
        assignment.setStatus(AssignmentStatus.ACTIVE);
        assignment.setAssignedAt(LocalDateTime.of(2026, 11, 1, 10, 0));
        return em.persistAndFlush(assignment);
    }

    @Test void completionCommentSurvivesReloadAndIsReturnedInBothLists() {
        var assignment = activeAssignment();
        Long id = assignment.getId();
        Long fundraiserId = assignment.getFundraiserId();
        String comment = "Допомогу доставлено. " + "я".repeat(479);
        var result = service.completeAssignment(id, new CompleteAssignmentRequest(comment));
        assertEquals(comment, result.closingComment());
        em.flush(); em.clear();

        var stored = em.find(FundraiserAssignment.class, id);
        assertEquals(comment, stored.getClosingComment());
        assertEquals(AssignmentStatus.COMPLETED, stored.getStatus());
        assertTrue(java.time.Duration.between(result.finishedAt().toInstant(java.time.ZoneOffset.UTC), stored.getFinishedAt().toInstant(java.time.ZoneOffset.UTC)).abs().toNanos() < 1000);
        assertEquals(FundraiserStatus.IN_PROGRESS, stored.getFundraiser().getStatus());
        var personal = service.getVolunteerAssignments(5L).getFirst();
        var team = service.getFundraiserAssignments(fundraiserId).getFirst();
        assertEquals(personal, team);
        assertEquals(fundraiserId, personal.fundraiserId());
        assertEquals("Збір №" + fundraiserId, personal.fundraiserTitle());
        assertEquals(FundraiserStatus.IN_PROGRESS, personal.fundraiserStatus());
        assertEquals(comment, personal.closingComment());
        assertEquals(stored.getAssignedAt(), personal.assignedAt());
        assertNull(personal.returnReason());
    }

    @Test void returnedReasonOf500CharactersSurvivesReload() {
        var assignment = activeAssignment();
        String reason = "р".repeat(500);
        service.returnAssignment(assignment.getId(), new ReturnAssignmentRequest(reason));
        em.flush(); em.clear();
        var history = service.getVolunteerAssignments(5L).getFirst();
        assertEquals(AssignmentStatus.RETURNED, history.status());
        assertEquals(reason, history.returnReason());
        assertNotNull(history.finishedAt());
        assertNull(history.closingComment());
    }

    @Test void oldCompletedAssignmentsWithoutCommentsRemainReadable() {
        var assignment = activeAssignment();
        assignment.setStatus(AssignmentStatus.COMPLETED);
        assignment.setFinishedAt(LocalDateTime.now());
        em.flush(); em.clear();
        assertNull(service.getVolunteerAssignments(5L).getFirst().closingComment());
    }

    @Test void repeatedCompletionCannotOverwriteStoredComment() {
        var assignment = activeAssignment();
        service.completeAssignment(assignment.getId(), new CompleteAssignmentRequest("Допомогу доставлено"));
        assertThrows(InvalidAssignmentStateException.class, () -> service.completeAssignment(assignment.getId(),
                new CompleteAssignmentRequest("Інший коментар завершення")));
        em.flush(); em.clear();
        assertEquals("Допомогу доставлено", service.getVolunteerAssignments(5L).getFirst().closingComment());
    }
    @Test void assigningVolunteerPersistsAssignmentAndMovesFundraiserToInProgress() {
        var fundraiser = new Fundraiser();
        fundraiser.setStatus(FundraiserStatus.PENDING_ASSIGNMENT);
        Long id = em.persistAndFlush(fundraiser).getId();
        var request = new com.example.help_bridge.fundraising.fundraiser.dto.request.AssignVolunteerRequest(5L);
        var assigned = service.assignVolunteerToFund(id, request);
        em.flush(); em.clear();
        assertEquals(FundraiserStatus.IN_PROGRESS, em.find(Fundraiser.class, id).getStatus());
        var history = service.getFundraiserAssignments(id);
        assertEquals(1, history.size());
        assertEquals(assigned.assignmentId(), history.getFirst().assignmentId());
        assertEquals(5L, history.getFirst().volunteerId());
        assertEquals(AssignmentStatus.ACTIVE, history.getFirst().status());
        assertNotNull(history.getFirst().assignedAt());
        assertThrows(InvalidAssignmentStateException.class, () -> service.assignVolunteerToFund(id, request));
        assertEquals(1, service.getFundraiserAssignments(id).size());
    }

    @Test void returningOneOfSeveralActiveAssignmentsKeepsFundraiserInProgress() {
        var first = activeAssignment();
        var second = new FundraiserAssignment();
        second.setFundraiser(first.getFundraiser());
        second.setVolunteerId(6L);
        second.setStatus(AssignmentStatus.ACTIVE);
        second = em.persistAndFlush(second);
        Long fundraiserId = first.getFundraiserId();
        service.returnAssignment(first.getId(), new ReturnAssignmentRequest("Не можу продовжити"));
        em.flush(); em.clear();
        assertEquals(FundraiserStatus.IN_PROGRESS, em.find(Fundraiser.class, fundraiserId).getStatus());
        service.returnAssignment(second.getId(), new ReturnAssignmentRequest("Також повертаю"));
        em.flush(); em.clear();
        assertEquals(FundraiserStatus.PENDING_ASSIGNMENT, em.find(Fundraiser.class, fundraiserId).getStatus());
    }

}
