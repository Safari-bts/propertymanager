package com.brightsafari.propertymanager.security;

import java.time.Clock;
import java.sql.Timestamp;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

import com.brightsafari.propertymanager.account.LandlordPrincipal;

/** Remembers when each landlord last signed in, for the admin centre, and clears their wrong-password count. */
@Component
public class LoginRecorder {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final LoginAttempts attempts;

    public LoginRecorder(JdbcTemplate jdbc, Clock clock, LoginAttempts attempts) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.attempts = attempts;
    }

    @EventListener
    public void onLogin(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getPrincipal() instanceof LandlordPrincipal p) {
            jdbc.update("UPDATE landlords SET last_login_at = ? WHERE id = ?", Timestamp.from(clock.instant()), p.id());
            attempts.cleared(p.email());
        }
    }
}
