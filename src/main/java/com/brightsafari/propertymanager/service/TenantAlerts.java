package com.brightsafari.propertymanager.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.ai.DraftedReminder;
import com.brightsafari.propertymanager.ai.ReminderFacts;
import com.brightsafari.propertymanager.ai.ReminderTemplates;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.MaintenanceStatus;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.domain.ReminderSource;
import com.brightsafari.propertymanager.domain.ReminderTone;
import com.brightsafari.propertymanager.domain.ReminderTopic;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.repository.LeaseRepository;
import com.brightsafari.propertymanager.repository.ReminderRepository;
import com.brightsafari.propertymanager.service.LeaseService.LeaseRow;
import com.brightsafari.propertymanager.web.Fmt;

/**
 * The reminders the signed-in landlord's tenants should get by email today. Nobody reviews these before they go out,
 * so the wording always comes from the built-in templates, never from Claude.
 */
@Component
public class TenantAlerts {

    /** Rent: a week before and the day before it is due. */
    static final int FIRST_NOTICE_DAYS = 7;
    static final int LAST_NOTICE_DAYS = 1;
    static final int LEASE_END_DAYS = 30;
    /** Late rent is firm after this many days. */
    static final int FIRM_AFTER_DAYS = 30;
    /** A repair is only news for a few days, so switching this on doesn't send out old ones. */
    static final int REPAIR_NEWS_DAYS = 7;
    /** No automatic reminder about the same thing this soon after the landlord sent one. */
    static final Duration AFTER_MANUAL = Duration.ofDays(3);

    /**
     * A reminder ready to send (not saved yet). {@code key} says what it is about, and is never sent twice.
     * {@code series} is set for late rent: the start of the keys that count towards its limit.
     */
    public record Alert(String key, String series, Reminder reminder) {}

    private final LeaseService leases;
    private final LeaseRepository leaseRepo;
    private final MaintenanceService maintenance;
    private final ReminderRepository reminders;
    private final ReminderTemplates templates;
    private final Fmt fmt;
    private final Clock clock;

    public TenantAlerts(LeaseService leases, LeaseRepository leaseRepo, MaintenanceService maintenance,
                        ReminderRepository reminders, ReminderTemplates templates, Fmt fmt, Clock clock) {
        this.leases = leases;
        this.leaseRepo = leaseRepo;
        this.maintenance = maintenance;
        this.reminders = reminders;
        this.templates = templates;
        this.fmt = fmt;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Alert> read(String landlordName) {
        LocalDate today = leases.today();
        Instant recent = clock.instant().minus(AFTER_MANUAL);
        List<Reminder> recentlySent = reminders.findAllWithDetails().stream()
                .filter(r -> r.isSent() && !r.isAutomatic() && r.getSentAt().isAfter(recent)).toList();
        List<Alert> out = new ArrayList<>();
        for (LeaseRow r : leases.active()) {
            if (!hasEmail(r.lease().getTenant())) {
                continue;
            }
            rent(r, landlordName, today, recentlySent, out);
            leaseEnd(r.lease(), landlordName, today, out);
        }
        for (MaintenanceRequest m : maintenance.list(null)) {
            repair(m, landlordName, today, recentlySent, out);
        }
        return out;
    }

    private void rent(LeaseRow row, String landlord, LocalDate today, List<Reminder> recentlySent, List<Alert> out) {
        Lease l = row.lease();
        RentStanding s = row.standing();
        if (recentlySent.stream().anyMatch(x -> x.getLease() != null && x.getLease().getId().equals(l.getId()))) {
            return;
        }
        String id = l.getId() + ":" + s.paidUntil() + ":";
        if (s.status() == RentStanding.Status.OVERDUE && s.daysLate() >= 1 && s.owed().signum() > 0) {
            ReminderTone tone = s.daysLate() > FIRM_AFTER_DAYS ? ReminderTone.FIRM : ReminderTone.FRIENDLY;
            String series = "t-late:" + id;
            out.add(alert(series + s.daysLate() / 7, series, ReminderTopic.ARREARS, tone, l, null, l.getTenant(),
                    s.owed(), s.paidUntil(), s.daysLate(), landlord, today));
        } else if (s.status() == RentStanding.Status.DUE_SOON && s.daysLeft() <= FIRST_NOTICE_DAYS
                && s.nextAmount().signum() > 0) {
            int step = s.daysLeft() <= LAST_NOTICE_DAYS ? LAST_NOTICE_DAYS : FIRST_NOTICE_DAYS;
            out.add(alert("t-due:" + id + step, null, ReminderTopic.RENT_DUE, ReminderTone.FRIENDLY, l, null,
                    l.getTenant(), s.nextAmount(), s.paidUntil(), 0, landlord, today));
        }
    }

    private void leaseEnd(Lease l, String landlord, LocalDate today, List<Alert> out) {
        LocalDate end = l.getEndDate();
        if (end == null || end.isBefore(today) || ChronoUnit.DAYS.between(today, end) > LEASE_END_DAYS) {
            return;
        }
        out.add(alert("t-end:" + l.getId() + ":" + end, null, ReminderTopic.LEASE_END, ReminderTone.FRIENDLY, l, null,
                l.getTenant(), null, end, 0, landlord, today));
    }

    private void repair(MaintenanceRequest m, String landlord, LocalDate today, List<Reminder> recentlySent,
                        List<Alert> out) {
        LocalDate news = switch (m.getStatus()) {
            case OPEN -> m.getReportedOn();
            case IN_PROGRESS -> LocalDate.ofInstant(m.getUpdatedAt(), clock.getZone());
            case RESOLVED -> m.getResolvedOn();
        };
        if (news == null || news.isBefore(today.minusDays(REPAIR_NEWS_DAYS))
                || recentlySent.stream().anyMatch(x -> x.getIssue() != null && x.getIssue().getId().equals(m.getId()))) {
            return;
        }
        Tenant t = m.getTenant() != null ? m.getTenant()
                : leaseRepo.findActiveByUnit(m.getUnit().getId()).map(Lease::getTenant).orElse(null);
        if (t == null || !hasEmail(t)) {
            return;
        }
        MaintenanceStatus status = m.getStatus();
        out.add(alert("t-repair:" + m.getId() + ":" + status, null, ReminderTopic.MAINTENANCE, ReminderTone.FRIENDLY,
                null, m, t, null, null, 0, landlord, today));
    }

    private Alert alert(String key, String series, ReminderTopic topic, ReminderTone tone, Lease lease,
                        MaintenanceRequest issue, Tenant tenant, BigDecimal amount, LocalDate date, long daysLate,
                        String landlord, LocalDate today) {
        var unit = lease != null ? lease.getUnit() : issue.getUnit();
        DraftedReminder text = templates.write(new ReminderFacts(topic, tone, ReminderService.firstName(tenant), landlord,
                ReminderService.place(unit, false), ReminderService.place(unit, true),
                amount == null ? null : fmt.money(amount), date == null ? null : date.toString(), daysLate,
                lease == null ? 0 : lease.getCycleMonths(), issue == null ? null : issue.getTitle(),
                issue == null ? null : issue.getStatus().name(), today.toString()));
        Reminder r = new Reminder(tenant, lease, issue, topic, tone, amount, text.english(), text.kiswahili(),
                ReminderSource.TEMPLATE);
        r.markAutomatic();
        return new Alert(key, series, r);
    }

    private static boolean hasEmail(Tenant t) {
        return t.getEmail() != null && !t.getEmail().isBlank();
    }
}
