package com.example.help_bridge.fundraising.fundraiser.service.impl;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fundraiser.spi.VolunteerAccess;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;

import com.example.help_bridge.fundraising.fundraiser.dto.request.AssignVolunteerRequest;
import com.example.help_bridge.fundraising.fundraiser.dto.request.CompleteAssignmentRequest;
import com.example.help_bridge.fundraising.fundraiser.dto.request.ReturnAssignmentRequest;
import com.example.help_bridge.fundraising.fundraiser.dto.response.AssignVolunteerResponse;
import com.example.help_bridge.fundraising.fundraiser.dto.response.CompleteAssignmentResponse;
import com.example.help_bridge.fundraising.fundraiser.dto.response.FundraiserAssignmentResponse;
import com.example.help_bridge.fundraising.fundraiser.dto.response.ReturnAssignmentResponse;
import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.spi.VolunteerDirectory;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.fundraiser.service.FundraiserAssignmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import com.example.help_bridge.fundraising.fundraiser.exception.AssignmentNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidAssignmentStateException;

import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class FundraiserAssignmentServiceImpl implements FundraiserAssignmentService {

    private final FundraiserAssignmentRepository assignmentJpaRepository;
    private final FundraiserRepository fundraiserRepository;
    private final VolunteerDirectory volunteerDirectory;
    private final FundraiserAccessPolicy access;
    private final VolunteerAccess volunteerAccess;
    private final FundraiserCloser closer;
    private final org.springframework.context.ApplicationEventPublisher events;

    @Override
    @AuditAction("ASSIGNMENT_COMPLETED")
    public CompleteAssignmentResponse completeAssignment(Long assignmentId, CompleteAssignmentRequest request) {
        FundraiserAssignment assignment = assignmentJpaRepository.findById(assignmentId)
                .orElseThrow(() -> new AssignmentNotFoundException("Assignment with the specified ID was not found"));

        access.requireAssignmentAction(assignment);

        if (!assignment.getStatus().canTransitionTo(AssignmentStatus.COMPLETED)) {
            throw new InvalidAssignmentStateException("Cannot transition assignment status from " + assignment.getStatus() + " to COMPLETED");
        }

        assignment.setStatus(AssignmentStatus.COMPLETED);
        assignment.setClosingComment(request.closingComment());
        assignment.setFinishedAt(LocalDateTime.now());
        assignmentJpaRepository.save(assignment);

        Fundraiser fundraiser = fundraiserRepository.findById(assignment.getFundraiserId())
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with the specified ID was not found"));

        int evidenceCount = fundraiser.getEvidences() == null ? 0 : fundraiser.getEvidences().size();
        // Completing the work with evidence attached closes the fundraiser (and its request) as well.
        if (FundraiserCloser.hasEvidence(fundraiser) && fundraiser.getStatus() != FundraiserStatus.CLOSED) {
            closer.close(fundraiser);
        }

        return new CompleteAssignmentResponse(
                assignment.getId(), 
                assignment.getFundraiserId(),
                assignment.getStatus(), 
                assignment.getFinishedAt(),
                fundraiser.getStatus(),
                evidenceCount,
                assignment.getClosingComment()
        );
    }

    @Override
    @AuditAction("ASSIGNMENT_RETURNED")
    public ReturnAssignmentResponse returnAssignment(Long assignmentId, ReturnAssignmentRequest request) {
        FundraiserAssignment assignment = assignmentJpaRepository.findById(assignmentId)
                .orElseThrow(() -> new AssignmentNotFoundException("Assignment with the specified ID was not found"));

        access.requireAssignmentAction(assignment);

        if (!assignment.getStatus().canTransitionTo(AssignmentStatus.RETURNED)) {
            throw new InvalidAssignmentStateException("Cannot transition assignment status from " + assignment.getStatus() + " to RETURNED");
        }

        assignment.setStatus(AssignmentStatus.RETURNED);
        assignment.setReturnReason(request.returnReason());
        assignment.setShortfallAmount(request.shortfallAmount());
        assignment.setFinishedAt(LocalDateTime.now());
        assignmentJpaRepository.save(assignment);

        Fundraiser fundraiser = assignment.getFundraiser();
        if (fundraiser != null && fundraiser.getStatus() == FundraiserStatus.IN_PROGRESS
                && !assignmentJpaRepository.existsByFundraiserIdAndStatus(fundraiser.getId(), AssignmentStatus.ACTIVE)) {
            fundraiser.setStatus(FundraiserStatus.PENDING_ASSIGNMENT);
        }

        return new ReturnAssignmentResponse(
                assignment.getId(), 
                assignment.getFundraiserId(),
                assignment.getStatus(), 
                assignment.getFinishedAt(),
                assignment.getReturnReason(),
                assignment.getShortfallAmount()
        );
    }

    @Override
    @AuditAction("VOLUNTEER_ASSIGNED_TO_FUNDRAISER")
    public AssignVolunteerResponse assignVolunteerToFund(Long fundraiserId, AssignVolunteerRequest request) {
        Fundraiser fundraiser = fundraiserRepository.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with the specified ID was not found"));

        access.requireAssign(fundraiser);
        if (fundraiser.getStatus() == FundraiserStatus.CLOSED || fundraiser.getStatus() == FundraiserStatus.CANCELLED) {
            throw new InvalidAssignmentStateException("Cannot assign a volunteer to a closed fundraiser");
        }
        volunteerDirectory.requireActiveVolunteer(request.volunteerId());
        access.requireAssignableVolunteer(fundraiser, request.volunteerId());
        if (assignmentJpaRepository.existsByFundraiserIdAndVolunteerIdAndStatus(
                fundraiserId, request.volunteerId(), AssignmentStatus.ACTIVE)) {
            throw new InvalidAssignmentStateException("Volunteer " + request.volunteerId()
                    + " already has an active assignment for this fundraiser");
        }

        FundraiserAssignment assignment = new FundraiserAssignment();
        assignment.setFundraiser(fundraiser);
        assignment.setVolunteerId(request.volunteerId());
        assignment.setStatus(AssignmentStatus.ACTIVE);
        assignment.setAssignedAt(LocalDateTime.now());

        FundraiserAssignment saved = assignmentJpaRepository.save(assignment);

        if (fundraiser.getStatus() == FundraiserStatus.PENDING_ASSIGNMENT) {
            fundraiser.setStatus(FundraiserStatus.IN_PROGRESS);
        }
        events.publishEvent(new com.example.help_bridge.fundraising.fundraiser.event.VolunteerAssignedEvent(
                saved.getId(), fundraiserId, request.volunteerId()));

        return new AssignVolunteerResponse(
                saved.getId(), 
                saved.getFundraiserId(),
                saved.getStatus(), 
                saved.getAssignedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<FundraiserAssignmentResponse> getFundraiserAssignments(Long fundraiserId) {
        var fundraiser = fundraiserRepository.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser not found"));
        access.requireAccess(fundraiser);
        return assignmentJpaRepository.findByFundraiserId(fundraiserId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FundraiserAssignmentResponse> getVolunteerAssignments(Long volunteerId) {
        volunteerAccess.requireReadVolunteer(volunteerId);
        return assignmentJpaRepository.findByVolunteerId(volunteerId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private FundraiserAssignmentResponse mapToResponse(FundraiserAssignment a) {
        return new FundraiserAssignmentResponse(
                a.getId(),
                a.getVolunteerId(),
                a.getStatus(),
                a.getAssignedAt(),
                a.getFinishedAt(),
                a.getReturnReason(),
                a.getFundraiserId(),
                a.getFundraiserId() == null ? null : "Збір №" + a.getFundraiserId(),
                a.getFundraiser() == null ? null : a.getFundraiser().getStatus(),
                a.getClosingComment(),
                a.getShortfallAmount()
        );
    }
}
