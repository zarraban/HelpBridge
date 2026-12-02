package com.example.help_bridge.common.security.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class BlockedAccountFilter extends OncePerRequestFilter {

    private final UserDetailsService userDetailsService;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public BlockedAccountFilter(UserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getName() != null && auth.getName().contains(":") && !isAllowed(auth.getName())) {
            logout.logout(request, response, auth);
            response.sendRedirect(request.getContextPath() + "/login?disabled");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isAllowed(String username) {
        try {
            var user = userDetailsService.loadUserByUsername(username);
            return user == null || (user.isEnabled() && user.isAccountNonLocked());
        } catch (UsernameNotFoundException e) {
            return true;
        }
    }
}
