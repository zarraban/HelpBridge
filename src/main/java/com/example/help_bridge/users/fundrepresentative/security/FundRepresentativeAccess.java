package com.example.help_bridge.users.fundrepresentative.security;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Boolean rules for {@code @PreAuthorize} on the representatives API. */
@Component("representativeAccess")
@RequiredArgsConstructor
public class FundRepresentativeAccess {

    private final FundRepresentativeRepository representatives;
    private final RequestAccessPolicy requestAccess;

    /** An administrator, or a representative of the same fund (colleagues see each other). */
    public boolean canRead(Long representativeId) {
        var viewer = viewer();
        if (viewer == null) return false;
        if (viewer.isAdmin()) return true;
        return viewer.isRepresentative() && representatives.findByIdWithFund(representativeId)
                .map(r -> r.getFund().getId().equals(viewer.fundId())).orElse(false);
    }

    public boolean canReadFund(Long fundId) {
        var viewer = viewer();
        return viewer != null && (viewer.isAdmin()
                || (viewer.isRepresentative() && viewer.fundId() != null && viewer.fundId().equals(fundId)));
    }

    /** An administrator, or the representative themself. */
    public boolean canChange(Long representativeId) {
        var viewer = viewer();
        if (viewer == null) return false;
        if (viewer.isAdmin()) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String name = auth.getName();
        String email = name.substring(name.indexOf(':') + 1);
        return viewer.isRepresentative() && representatives.findById(representativeId)
                .map(r -> r.getEmail().equalsIgnoreCase(email)).orElse(false);
    }

    private RequestAccessPolicy.Viewer viewer() {
        try {
            return requestAccess.currentViewer();
        } catch (AccessDeniedException e) {
            return null;
        }
    }
}
