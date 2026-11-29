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

/**
 * A representative of a fund that an administrator has not approved (yet, or at all) works with nothing but the
 * status of the application: their fund's page, resubmitting it after a rejection, their profile and logout.
 * Everything else sends them back to the fund's page.
 */
public class UnapprovedFundFilter extends OncePerRequestFilter {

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
                boolean ownFundPage = path.equals("/funds/" + viewer.fundId())
                        || path.equals("/funds/" + viewer.fundId() + "/resubmit");
                boolean otherAllowed = ALLOWED.matcher(path).matches() && !path.startsWith("/funds/");
                request.setAttribute("fundPending", true);
                if (!ownFundPage && !otherAllowed) {
                    response.sendRedirect(request.getContextPath() + "/funds/" + viewer.fundId());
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
