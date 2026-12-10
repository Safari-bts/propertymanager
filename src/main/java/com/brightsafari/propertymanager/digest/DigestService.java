package com.brightsafari.propertymanager.digest;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * The morning email. Each landlord is looked at once a day and emailed only when something is new since their last
 * one; that email then lists everything that needs attention.
 */
@Service
public class DigestService {

    private static final Logger log = LoggerFactory.getLogger(DigestService.class);

    /** Our email plan allows 100 a day; the rest is kept for sign-in and password codes. */
    static final int MAX_PER_DAY = 60;

    private final JdbcTemplate jdbc;
    private final LandlordRepository landlords;
    private final DigestReader reader;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;

    public DigestService(JdbcTemplate jdbc, LandlordRepository landlords, DigestReader reader, Mailer mailer,
                         Emails emails, Clock clock) {
        this.jdbc = jdbc;
        this.landlords = landlords;
        this.reader = reader;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
    }

    /** Emails everyone not yet looked at today. Safe to call again and again: each landlord is done once a day. */
    public int sendAll() {
        LocalDate today = LocalDate.now(clock);
        jdbc.update("DELETE FROM digest_alerts WHERE sent_at < now() - interval '1 year'");
        // Longest without an email first, so nobody is left out for good if the daily limit is reached.
        List<Long> ids = jdbc.queryForList("""
                SELECT id FROM landlords
                WHERE digest_enabled AND NOT is_demo AND suspended_at IS NULL AND email_verified_at IS NOT NULL
                  AND digest_checked_on IS DISTINCT FROM ?
                ORDER BY digest_sent_on NULLS FIRST, id""", Long.class, today);
        int sent = 0;
        for (Long id : ids) {
            Integer usedToday = jdbc.queryForObject("SELECT count(*) FROM landlords WHERE digest_sent_on = ?",
                    Integer.class, today);
            if (usedToday != null && usedToday >= MAX_PER_DAY) {
                log.warn("Morning emails: the daily limit of {} is reached; the rest wait until tomorrow", MAX_PER_DAY);
                break;
            }
            try {
                if (sendTo(id)) {
                    sent++;
                }
            } catch (RuntimeException e) {
                // One landlord's problem must not stop the others. They are tried again tomorrow.
                log.error("Morning email for landlord {} failed", id, e);
            }
        }
        return sent;
    }

    /** True if an email went out. */
    boolean sendTo(Long landlordId) {
        LocalDate today = LocalDate.now(clock);
        // Claiming the day first means a restart, or a second server, can't send it twice.
        int claimed = jdbc.update("UPDATE landlords SET digest_checked_on = ? "
                + "WHERE id = ? AND digest_enabled AND digest_checked_on IS DISTINCT FROM ?", today, landlordId, today);
        if (claimed == 0) {
            return false;
        }
        Landlord l = landlords.findById(landlordId).orElseThrow();
        List<DigestItem> items = readAs(l);
        Set<String> told = new HashSet<>(jdbc.queryForList(
                "SELECT alert_key FROM digest_alerts WHERE landlord_id = ?", String.class, landlordId));
        if (items.stream().allMatch(i -> told.contains(i.key()))) {
            return false;
        }
        try {
            mailer.send(DigestEmail.of(l, items, emails));
        } catch (MailFailedException e) {
            log.warn("Morning email for landlord {} not sent: {}", landlordId, e.getReasonKey());
            return false;
        }
        for (DigestItem i : items) {
            jdbc.update("INSERT INTO digest_alerts (landlord_id, alert_key) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    landlordId, i.key());
        }
        jdbc.update("UPDATE landlords SET digest_sent_on = ? WHERE id = ?", today, landlordId);
        return true;
    }

    /** Reads as that landlord, so the usual data separation applies here too. */
    private List<DigestItem> readAs(Landlord l) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            LandlordPrincipal p = LandlordPrincipal.of(l);
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p, null, p.getAuthorities()));
            SecurityContextHolder.setContext(ctx);
            return reader.read("sw".equals(l.getPreferredLocale()));
        } finally {
            SecurityContextHolder.clearContext();
            if (previous.getAuthentication() != null) {
                SecurityContextHolder.setContext(previous);
            }
        }
    }
}
