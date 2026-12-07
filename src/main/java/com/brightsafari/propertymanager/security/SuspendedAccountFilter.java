package com.brightsafari.propertymanager.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.brightsafari.propertymanager.account.LandlordPrincipal;

/**
 * Signs a landlord out on their next click once an admin suspends (or removes) the account, instead of
 * waiting for their session to expire. One primary-key lookup per page request; static files are skipped.
 */
public class SuspendedAccountFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbc;

    public SuspendedAccountFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/img/")
                || path.equals("/favicon.svg") || path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LandlordPrincipal p && !canStay(p.id())) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            response.sendRedirect(request.getContextPath() + "/login?suspended");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean canStay(Long landlordId) {
        Boolean active = jdbc.query("SELECT suspended_at IS NULL FROM landlords WHERE id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, landlordId);
        return Boolean.TRUE.equals(active);
    }
}
