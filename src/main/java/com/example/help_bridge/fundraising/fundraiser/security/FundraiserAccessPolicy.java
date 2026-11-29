package com.example.help_bridge.fundraising.fundraiser.security;

import com.example.help_bridge.fundraising.fundraiser.spi.VolunteerAccess;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;

import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FundraiserAccessPolicy {
    private final RequestAccessPolicy requestAccess;
    private final VolunteerAccess volunteers;
    private final FundraiserAssignmentRepository assignments;
    private final RequestRepository requests;

    public RequestAccessPolicy.Viewer currentViewer() {
        var viewer = requestAccess.currentViewer();
        // A fund that is not approved yet only follows the status of its application: no fundraisers, no team.
        if (!viewer.isAdmin() && !viewer.isApprovedRepresentative()) {
            throw denied();
        }
        return viewer;
    }

    public void requireAccess(Fundraiser fundraiser) {
        var viewer = currentViewer();
        if (viewer.isAdmin()) return;
        if (fundraiser.getRequestId() == null || !requests.existsByIdAndFundId(fundraiser.getRequestId(), viewer.fundId())) {
            throw denied();
        }
    }

    /** The applicant who owns the request may follow its fundraiser; so may administrators. */
    public void requireApplicantView(Long requestId) {
        var viewer = requestAccess.currentViewer();
        if (viewer.isAdmin()) return;
        var request = requests.findById(requestId).orElseThrow(FundraiserAccessPolicy::denied);
        if (!viewer.ownsUser(request.getRequester().getId())) throw denied();
    }

    /**
     * Keeping the donor list of a fundraiser and mailing it: a volunteer who works (or worked) on this fundraiser,
     * the approved fund that owns it, or an administrator.
     */
    public void requireDonorWork(Fundraiser fundraiser) {
        if (volunteers.isVolunteer()) {
            Long volunteerId = volunteers.currentVolunteerId();
            boolean works = assignments.findByFundraiserId(fundraiser.getId()).stream()
                    .anyMatch(a -> volunteerId.equals(a.getVolunteerId())
                            && (a.getStatus() == AssignmentStatus.ACTIVE || a.getStatus() == AssignmentStatus.COMPLETED));
            if (!works) throw denied();
            return;
        }
        requireAccess(fundraiser);
    }

    /** Giving a fundraiser to a volunteer is the job of the approved fund that booked the request, not of an administrator. */
    public void requireAssign(Fundraiser fundraiser) {
        var viewer = currentViewer();
        if (!viewer.isRepresentative()) throw denied();
        requireAccess(fundraiser);
    }

    public void requireView(Fundraiser fundraiser) {
        if (volunteers.isVolunteer()) {
            Long volunteerId = volunteers.currentVolunteerId();
            if (assignments.findByFundraiserId(fundraiser.getId()).stream()
                    .noneMatch(a -> volunteerId.equals(a.getVolunteerId()))) throw denied();
        } else {
            requireAccess(fundraiser);
        }
    }

    public void requireAssignmentAction(FundraiserAssignment assignment) {
        if (volunteers.isVolunteer()) {
            if (!volunteers.currentVolunteerId().equals(assignment.getVolunteerId())) throw denied();
        } else {
            requireRepresentative(assignment.getFundraiser());
        }
    }

    public void requireRepresentative(Fundraiser fundraiser) {
        if (!currentViewer().isRepresentative()) throw denied();
        requireAccess(fundraiser);
    }

    public void requireAddEvidence(Fundraiser fundraiser) {
        if (volunteers.isVolunteer()) {
            if (!assignments.existsByFundraiserIdAndVolunteerIdAndStatus(fundraiser.getId(),
                    volunteers.currentVolunteerId(), AssignmentStatus.ACTIVE)) throw denied();
        } else {
            requireRepresentative(fundraiser);
        }
    }

    public void requireAssignableVolunteer(Fundraiser fundraiser, Long volunteerId) {
        requireAccess(fundraiser);
        var request = requests.findById(fundraiser.getRequestId()).orElseThrow(FundraiserAccessPolicy::denied);
        volunteers.requireActiveInFund(volunteerId, request.getFund() == null ? null : request.getFund().getId());
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("You do not have access to this fundraiser");
    }
}
