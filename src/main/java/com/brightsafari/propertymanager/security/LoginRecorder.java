package com.brightsafari.propertymanager.security;

import java.time.Clock;
import java.sql.Timestamp;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

import com.brightsafari.propertymanager.account.LandlordPrincipal;

/** Remembers when each landlord last signed in, for the admin centre. */
@Component
public class LoginRecorder {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public LoginRecorder(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @EventListener
    public void onLogin(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getPrincipal() instanceof LandlordPrincipal p) {
            jdbc.update("UPDATE landlords SET last_login_at = ? WHERE id = ?", Timestamp.from(clock.instant()), p.id());
        }
    }
}
