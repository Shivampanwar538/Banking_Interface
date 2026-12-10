package com.shivam.bankinginterface.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/** Limits API access while a user has a temporary password. */
public class PasswordChangeFilter extends OncePerRequestFilter {
    private static final Set<String> ALLOWED =
            Set.of("/api/auth/me", "/api/auth/password", "/api/auth/logout", "/api/auth/csrf");

    /** Allows only session and password endpoints while a password change is required. */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean blocked = auth != null
                && auth.getPrincipal() instanceof AppUserDetails details
                && details.user().mustChangePassword()
                && request.getRequestURI().startsWith("/api/")
                && !ALLOWED.contains(request.getRequestURI());
        if (blocked) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"PASSWORD_CHANGE_REQUIRED\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}