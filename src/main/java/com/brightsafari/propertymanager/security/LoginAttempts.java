package com.brightsafari.propertymanager.security;

import java.time.Duration;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Slows down password guessing. After 5 wrong passwords for one email within 15 minutes, that email can't sign in
 * for up to 15 minutes, even with the right password; resetting the password lifts the lock. One IP address may
 * also fail at most 30 times in 15 minutes, across all emails. The same rules apply to emails with no account,
 * so the lock doesn't reveal who has one.
 */
@Component
public class LoginAttempts {

    public static final int MAX_PER_EMAIL = 5;
    public static final int MAX_PER_IP = 30;
    public static final Duration WINDOW = Duration.ofMinutes(15);

    private static final Logger log = LoggerFactory.getLogger(LoginAttempts.class);

    private final RateLimiter limiter;
    private final boolean perIp;

    public LoginAttempts(RateLimiter limiter, @Value("${app.security.per-ip-limits:true}") boolean perIp) {
        this.limiter = limiter;
        this.perIp = perIp;
    }

    public boolean blocked(String email, String ip) {
        return limiter.isOver(emailKey(email), MAX_PER_EMAIL, WINDOW)
                || (perIp && limiter.isOver(ipKey(ip), MAX_PER_IP, WINDOW));
    }

    public void failed(String email, String ip) {
        limiter.record(emailKey(email));
        limiter.record(ipKey(ip));
        if (limiter.isOver(emailKey(email), MAX_PER_EMAIL, WINDOW)) {
            log.warn("Sign-in locked for 15 minutes after repeated wrong passwords (ip {})", ip);
        }
    }

    /** A successful sign-in or a password reset clears the email's count. */
    public void cleared(String email) {
        limiter.clear(emailKey(email));
    }

    private static String emailKey(String email) {
        return "login:email:" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }

    private static String ipKey(String ip) {
        return "login:ip:" + ip;
    }
}
