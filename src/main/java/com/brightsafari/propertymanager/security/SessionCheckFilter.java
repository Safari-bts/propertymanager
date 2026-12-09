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
 * Ends a landlord's session on their next click when it should no longer be valid, instead of waiting for it to
 * expire: the account was suspended or deleted, the password changed, or they signed out everywhere.
 * One primary-key lookup per page request; static files are skipped.
 */
public class SessionCheckFilter extends OncePerRequestFilter {

    private enum State { OK, SUSPENDED, ENDED }

    private final JdbcTemplate jdbc;

    public SessionCheckFilter(JdbcTemplate jdbc) {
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
        if (auth != null && auth.getPrincipal() instanceof LandlordPrincipal p) {
            State state = state(p);
            if (state != State.OK) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.sendRedirect(request.getContextPath()
                        + (state == State.SUSPENDED ? "/login?suspended" : "/login?ended"));
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private State state(LandlordPrincipal p) {
        return jdbc.query("SELECT suspended_at IS NOT NULL, session_stamp FROM landlords WHERE id = ?", rs -> {
            if (!rs.next()) {
                return State.ENDED; // the account was deleted
            }
            if (rs.getBoolean(1)) {
                return State.SUSPENDED;
            }
            return rs.getInt(2) == p.stamp() ? State.OK : State.ENDED;
        }, p.id());
    }
}
