package com.example.help_bridge.common.security.filter;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

public class UnapprovedFundFilter extends OncePerRequestFilter {

    private static final String FUND_PATH_PREFIX = "/funds/";

    private static final Pattern ALLOWED = Pattern.compile(
            "^/(login|logout|error(/.*)?|css/.*|js/.*|profile(/.*)?|verify-email|resend-verification"
                    + "|forgot-password|reset-password|funds/\\d+(/resubmit)?)$");

    private final org.springframework.beans.factory.ObjectProvider<RequestAccessPolicy> access;

    public UnapprovedFundFilter(org.springframework.beans.factory.ObjectProvider<RequestAccessPolicy> access) {
        this.access = access;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_FUND_REPRESENTATIVE"))) {
            var viewer = viewer();
            if (viewer != null && viewer.isRepresentative() && viewer.fundId() != null && !viewer.isApprovedRepresentative()) {
                String path = request.getRequestURI().substring(request.getContextPath().length());
                boolean ownFundPage = path.equals(FUND_PATH_PREFIX + viewer.fundId())
                        || path.equals(FUND_PATH_PREFIX + viewer.fundId() + "/resubmit");
                boolean otherAllowed = ALLOWED.matcher(path).matches() && !path.startsWith(FUND_PATH_PREFIX);
                request.setAttribute("fundPending", true);
                if (!ownFundPage && !otherAllowed) {
                    response.sendRedirect(request.getContextPath() + FUND_PATH_PREFIX + viewer.fundId());
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    private RequestAccessPolicy.Viewer viewer() {
        try {
            RequestAccessPolicy policy = access.getIfAvailable();
            return policy == null ? null : policy.currentViewer();
        } catch (AccessDeniedException e) {
            return null;
        }
    }
}
