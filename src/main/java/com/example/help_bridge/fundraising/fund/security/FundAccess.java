package com.example.help_bridge.fundraising.fund.security;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component("fundAccess")
@RequiredArgsConstructor
public class FundAccess {

    private final RequestAccessPolicy requestAccess;

    public boolean canView(Long fundId) {
        try {
            requestAccess.currentViewer().requireBookingFund(fundId);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }

    public boolean canManage(Long fundId) {
        try {
            requestAccess.currentViewer().requireFundView(fundId);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }
}
