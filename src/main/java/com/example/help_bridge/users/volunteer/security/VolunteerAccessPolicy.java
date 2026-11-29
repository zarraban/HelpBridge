package com.example.help_bridge.users.volunteer.security;

import com.example.help_bridge.users.volunteer.entity.VolunteerStatus;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class VolunteerAccessPolicy implements com.example.help_bridge.fundraising.fundraiser.spi.VolunteerAccess {
    private final RequestAccessPolicy requestAccess;
    private final VolunteerRepository volunteers;

    /** Adding, changing and removing volunteers: only the approved representative of the volunteer's own fund. */
    public void requireManageFund(Long fundId) {
        requestAccess.currentViewer().requireApprovedRepresentative(fundId);
    }

    /** Reading a fund's volunteers: its approved representative, or an administrator who only looks. */
    public void requireViewFund(Long fundId) {
        requestAccess.currentViewer().requireFundView(fundId);
    }

    @Override
    public Long currentVolunteerId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken
                || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_VOLUNTEER"))) {
            throw new AccessDeniedException("Volunteer access required");
        }
        String name = auth.getName();
        return volunteers.findByEmail(name.substring(name.indexOf(':') + 1))
                .filter(v -> v.isActive()).orElseThrow(() -> new AccessDeniedException("Active volunteer required")).getId();
    }

    @Override
    public boolean isVolunteer() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_VOLUNTEER"));
    }

    /** Boolean form of {@link #requireReadVolunteer} for {@code @PreAuthorize}. */
    public boolean canReadVolunteer(Long volunteerId) {
        try {
            if (!isVolunteer() && requestAccess.currentViewer().isAdmin()) {
                return true;
            }
            requireReadVolunteer(volunteerId);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }

    @Override
    public void requireReadVolunteer(Long volunteerId) {
        if (isVolunteer()) {
            if (!currentVolunteerId().equals(volunteerId)) throw new AccessDeniedException("Not your assignments");
        } else {
            var volunteer = volunteers.findById(volunteerId)
                    .orElseThrow(() -> new AccessDeniedException("Volunteer access denied"));
            requireViewFund(volunteer.getFund().getId());
        }
    }

    @Override
    public void requireActiveInFund(Long volunteerId, Long fundId) {
        if (fundId == null || volunteers.findByFundIdAndIdAndStatus(fundId, volunteerId,
                VolunteerStatus.ACTIVE).isEmpty()) {
            throw new AccessDeniedException("Volunteer must be active in the fundraiser's fund");
        }
    }
}
