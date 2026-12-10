package com.brightsafari.propertymanager.digest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.brightsafari.propertymanager.account.ActingLandlord;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.repository.ReminderRepository;
import com.brightsafari.propertymanager.service.TenantAlerts;
import com.brightsafari.propertymanager.service.TenantAlerts.Alert;

/**
 * Emails tenants their reminders automatically: rent due, rent overdue (weekly), a lease ending and repair updates.
 * Each landlord's tenants are looked at once a day, each thing is said once, and everything sent is kept in the
 * landlord's reminder history.
 */
@Service
public class TenantReminderSender {

    private static final Logger log = LoggerFactory.getLogger(TenantReminderSender.class);

    /** With the landlords' morning emails this stays below our email plan's 100 a day, leaving room for codes. */
    static final int MAX_PER_DAY = 50;
    /** After this many weekly reminders about the same late rent, it is for the landlord to follow up. */
    static final int MAX_LATE_REMINDERS = 12;

    private final JdbcTemplate jdbc;
    private final LandlordRepository landlords;
    private final ReminderRepository reminders;
    private final TenantAlerts alerts;
    private final ActingLandlord acting;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;
    private final long pauseMillis;

    public TenantReminderSender(JdbcTemplate jdbc, LandlordRepository landlords, ReminderRepository reminders,
                                TenantAlerts alerts, ActingLandlord acting, Mailer mailer, Emails emails, Clock clock,
                                @Value("${app.digest.pause-millis:600}") long pauseMillis) {
        this.jdbc = jdbc;
        this.landlords = landlords;
        this.reminders = reminders;
        this.alerts = alerts;
        this.acting = acting;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
        this.pauseMillis = pauseMillis;
    }

    /** Sends what is due for every landlord not yet looked at today; returns how many emails went out. */
    public int sendAll() {
        LocalDate today = LocalDate.now(clock);
        List<Long> ids = jdbc.queryForList("""
                SELECT id FROM landlords
                WHERE tenant_reminders_enabled AND NOT is_demo AND suspended_at IS NULL AND email_verified_at IS NOT NULL
                  AND tenant_reminders_checked_on IS DISTINCT FROM ?
                ORDER BY id""", Long.class, today);
        int sent = 0;
        for (Long id : ids) {
            int left = MAX_PER_DAY - sentToday(today);
            if (left <= 0) {
                log.warn("Tenant reminders: the daily limit of {} is reached; the rest wait until tomorrow", MAX_PER_DAY);
                break;
            }
            // Claiming the day first means a restart, or a second server, can't send it twice.
            if (jdbc.update("UPDATE landlords SET tenant_reminders_checked_on = ? WHERE id = ? "
                    + "AND tenant_reminders_enabled AND tenant_reminders_checked_on IS DISTINCT FROM ?", today, id, today) == 0) {
                continue;
            }
            try {
                Landlord l = landlords.findById(id).orElseThrow();
                sent += acting.as(l, () -> sendFor(l, left));
            } catch (RuntimeException e) {
                // One landlord's problem must not stop the others. They are tried again tomorrow.
                log.error("Tenant reminders for landlord {} failed", id, e);
            }
        }
        return sent;
    }

    private int sendFor(Landlord l, int limit) {
        int sent = 0;
        for (Alert a : alerts.read(l.getFullName())) {
            if (sent >= limit) {
                break;
            }
            if (a.series() != null && sentInSeries(l.getId(), a.series()) >= MAX_LATE_REMINDERS) {
                continue;
            }
            // Noted before sending: better a missed reminder than the same one twice.
            if (jdbc.update("INSERT INTO digest_alerts (landlord_id, alert_key) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    l.getId(), a.key()) == 0) {
                continue;
            }
            Reminder r = a.reminder();
            try {
                mailer.send(emails.automaticReminder(r, l.getFullName(), l.getEmail()));
            } catch (MailFailedException e) {
                jdbc.update("DELETE FROM digest_alerts WHERE landlord_id = ? AND alert_key = ?", l.getId(), a.key());
                log.warn("Tenant reminder for landlord {} not sent: {}", l.getId(), e.getReasonKey());
                if ("mail.error.quota".equals(e.getReasonKey())) {
                    break;
                }
                continue;
            }
            sent++;
            r.markSent(clock.instant(), Reminder.VIA_EMAIL);
            reminders.save(r);
            pause();
        }
        return sent;
    }

    private int sentInSeries(Long landlordId, String series) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM digest_alerts WHERE landlord_id = ? AND starts_with(alert_key, ?)",
                Integer.class, landlordId, series);
        return n == null ? 0 : n;
    }

    private int sentToday(LocalDate today) {
        Instant start = today.atStartOfDay(clock.getZone()).toInstant();
        Integer n = jdbc.queryForObject("SELECT count(*) FROM reminders WHERE automatic AND sent_at >= ?", Integer.class,
                java.sql.Timestamp.from(start));
        return n == null ? 0 : n;
    }

    /** Our email provider accepts only a couple of emails a second. */
    private void pause() {
        try {
            Thread.sleep(pauseMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
