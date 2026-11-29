package com.example.help_bridge.fundraising.fund.security;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Boolean rules for {@code @PreAuthorize}: who may touch a fund through the API. */
@Component("fundAccess")
@RequiredArgsConstructor
public class FundAccess {

    private final RequestAccessPolicy requestAccess;

    /** An administrator, or a representative of this fund, whatever the fund's status (they may follow it). */
    public boolean canView(Long fundId) {
        try {
            requestAccess.currentViewer().requireBookingFund(fundId);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }

    /** An administrator, or a representative of this fund once the fund is approved. */
    public boolean canManage(Long fundId) {
        try {
            requestAccess.currentViewer().requireFundView(fundId);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }
}
