package com.brightsafari.propertymanager.digest;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.brightsafari.propertymanager.account.ActingLandlord;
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

    /** Our email plan allows 100 a day: tenants' reminders have their own share, and the rest is for codes. */
    static final int MAX_PER_DAY = 30;

    private final JdbcTemplate jdbc;
    private final LandlordRepository landlords;
    private final DigestReader reader;
    private final ActingLandlord acting;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;
    private final long pauseMillis;

    public DigestService(JdbcTemplate jdbc, LandlordRepository landlords, DigestReader reader,
                         ActingLandlord acting, Mailer mailer,
                         Emails emails, Clock clock,
                         @Value("${app.digest.pause-millis:600}") long pauseMillis) {
        this.jdbc = jdbc;
        this.landlords = landlords;
        this.reader = reader;
        this.acting = acting;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
        this.pauseMillis = pauseMillis;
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
                    Thread.sleep(pauseMillis); // our email provider accepts only a couple a second
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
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
        return acting.as(l, () -> reader.read("sw".equals(l.getPreferredLocale())));
    }
}
