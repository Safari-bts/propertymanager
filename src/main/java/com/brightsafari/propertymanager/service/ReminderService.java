package com.brightsafari.propertymanager.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.admin.AppSettings;
import com.brightsafari.propertymanager.ai.DraftUnavailableException;
import com.brightsafari.propertymanager.ai.DraftedReminder;
import com.brightsafari.propertymanager.ai.ReminderFacts;
import com.brightsafari.propertymanager.ai.ReminderTemplates;
import com.brightsafari.propertymanager.ai.ReminderWriter;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.domain.ReminderSource;
import com.brightsafari.propertymanager.domain.ReminderTone;
import com.brightsafari.propertymanager.domain.ReminderTopic;
import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.repository.LeaseRepository;
import com.brightsafari.propertymanager.repository.ReminderRepository;
import com.brightsafari.propertymanager.service.LeaseService.LeaseRow;
import com.brightsafari.propertymanager.web.Fmt;

/**
 * Reminders to tenants: who needs one, drafting (Claude first, the built-in template if Claude is unavailable),
 * the landlord's edits, marking a reminder sent, and emailing it when the landlord asks. Automatic reminders are in {@link TenantAlerts}.
 */
@Service
@Transactional
public class ReminderService {

    /** The reminder could not be drafted because nobody rents the space the issue is on. */
    public static class NoTenantException extends RuntimeException {}

    /** The reminder can't be emailed because the tenant has no email address. */
    public static class NoEmailException extends RuntimeException {}

    /** A draft, plus the reason Claude wasn't used (a message key), or null when Claude wrote it. */
    public record DraftResult(Reminder reminder, String fallbackReasonKey) {}

    /** Someone who may need a reminder now. Exactly one of leaseId / issueId is set. */
    public record Suggestion(ReminderTopic topic, Long leaseId, Long issueId, String tenantName, String tenantInitials,
                             String place, String amount, long days, String issueTitle, LocalDate lastSentOn) {}

    private final ReminderRepository reminders;
    private final LeaseService leases;
    private final LeaseRepository leaseRepo;
    private final MaintenanceService maintenance;
    private final ReminderWriter claude;
    private final ReminderTemplates templates;
    private final Fmt fmt;
    private final CurrentLandlordResolver current;
    private final Clock clock;
    private final Mailer mailer;
    private final Emails emails;
    private final AppSettings settings;
    private final LandlordRepository landlordRepo;

    public ReminderService(ReminderRepository reminders, LeaseService leases, LeaseRepository leaseRepo,
                           MaintenanceService maintenance, ReminderWriter claude, ReminderTemplates templates, Fmt fmt,
                           CurrentLandlordResolver current, Clock clock, Mailer mailer, Emails emails,
                           AppSettings settings, LandlordRepository landlordRepo) {
        this.reminders = reminders;
        this.leases = leases;
        this.leaseRepo = leaseRepo;
        this.maintenance = maintenance;
        this.claude = claude;
        this.templates = templates;
        this.fmt = fmt;
        this.current = current;
        this.clock = clock;
        this.mailer = mailer;
        this.emails = emails;
        this.settings = settings;
        this.landlordRepo = landlordRepo;
    }

    // ----- Who needs a reminder -----

    /** Overdue tenants (most late first), then rent due within 30 days, then open repairs with a known tenant. */
    @Transactional(readOnly = true)
    public List<Suggestion> suggestions() {
        Map<String, LocalDate> lastSent = lastSent();
        List<Suggestion> out = new ArrayList<>();
        List<LeaseRow> active = leases.active();
        active.stream().filter(r -> r.standing().status() == RentStanding.Status.OVERDUE)
                .sorted(Comparator.comparingLong((LeaseRow r) -> -r.standing().daysLate()))
                .forEach(r -> out.add(leaseSuggestion(r, ReminderTopic.ARREARS, r.standing().owed(),
                        r.standing().daysLate(), lastSent)));
        active.stream().filter(r -> r.standing().status() == RentStanding.Status.DUE_SOON)
                .sorted(Comparator.comparingLong((LeaseRow r) -> r.standing().daysLeft()))
                .forEach(r -> out.add(leaseSuggestion(r, ReminderTopic.RENT_DUE, r.standing().nextAmount(),
                        r.standing().daysLeft(), lastSent)));
        for (MaintenanceRequest m : maintenance.list(null)) {
            if (!m.isOpen()) continue;
            Tenant t = tenantFor(m);
            if (t == null) continue;
            out.add(new Suggestion(ReminderTopic.MAINTENANCE, null, m.getId(), t.getFullName(), t.getInitials(),
                    m.getUnit().getDisplayName(), null, 0, m.getTitle(), lastSent.get("I" + m.getId())));
        }
        return out;
    }

    private Suggestion leaseSuggestion(LeaseRow r, ReminderTopic topic, BigDecimal amount, long days,
                                       Map<String, LocalDate> lastSent) {
        Lease l = r.lease();
        return new Suggestion(topic, l.getId(), null, l.getTenant().getFullName(), l.getTenant().getInitials(),
                l.getUnit().getDisplayName(), fmt.money(amount), days, null, lastSent.get("L" + l.getId()));
    }

    /** When each lease ("L12") or issue ("I7") last had a reminder marked sent. */
    private Map<String, LocalDate> lastSent() {
        Map<String, LocalDate> last = new HashMap<>();
        for (Reminder r : reminders.findAllWithDetails()) {
            if (!r.isSent()) continue;
            LocalDate on = LocalDate.ofInstant(r.getSentAt(), clock.getZone());
            String key = r.getLease() != null ? "L" + r.getLease().getId() : "I" + r.getIssue().getId();
            last.merge(key, on, (a, b) -> a.isAfter(b) ? a : b);
        }
        return last;
    }

    // ----- Drafting -----

    /** Draft a rent reminder for an active lease: ARREARS if overdue, otherwise RENT_DUE. */
    public DraftResult draftForLease(Long leaseId, ReminderTone tone) {
        Lease lease = leases.get(leaseId);
        if (!lease.isActive()) {
            throw new IllegalStateException("Lease has ended");
        }
        RentStanding s = leases.standing(lease);
        boolean overdue = s.status() == RentStanding.Status.OVERDUE;
        ReminderTopic topic = overdue ? ReminderTopic.ARREARS : ReminderTopic.RENT_DUE;
        BigDecimal amount = overdue ? s.owed()
                : s.nextAmount().signum() > 0 ? s.nextAmount()
                : lease.getCycleAmount().subtract(s.credit()).max(BigDecimal.ZERO);
        Unit u = lease.getUnit();
        ReminderFacts facts = new ReminderFacts(topic, tone, firstName(lease.getTenant()), landlordName(),
                place(u, false), place(u, true), fmt.money(amount), s.paidUntil().toString(), s.daysLate(),
                lease.getCycleMonths(), null, null, leases.today().toString());
        return save(facts, lease.getTenant(), lease, null, amount);
    }

    /** Draft an update about a repair, to the tenant who reported it (or whoever rents the space now). */
    public DraftResult draftForIssue(Long issueId, ReminderTone tone) {
        MaintenanceRequest m = maintenance.get(issueId);
        Tenant t = tenantFor(m);
        if (t == null) {
            throw new NoTenantException();
        }
        Unit u = m.getUnit();
        ReminderFacts facts = new ReminderFacts(ReminderTopic.MAINTENANCE, tone, firstName(t), landlordName(),
                place(u, false), place(u, true), null, null, 0, 0, m.getTitle(), m.getStatus().name(),
                leases.today().toString());
        return save(facts, t, null, m, null);
    }

    private DraftResult save(ReminderFacts facts, Tenant tenant, Lease lease, MaintenanceRequest issue,
                             BigDecimal amount) {
        DraftedReminder text;
        ReminderSource source;
        String fallback = null;
        try {
            if (!settings.aiEnabled()) { // switched off in the admin centre
                throw new DraftUnavailableException("reminder.ai.disabled", "Claude drafts are switched off", null);
            }
            text = claude.write(facts);
            source = ReminderSource.CLAUDE;
        } catch (DraftUnavailableException e) {
            text = templates.write(facts);
            source = ReminderSource.TEMPLATE;
            fallback = e.getReasonKey();
        }
        Reminder r = reminders.save(new Reminder(tenant, lease, issue, facts.topic(), facts.tone(), amount,
                text.english(), text.kiswahili(), source));
        return new DraftResult(r, fallback);
    }

    // ----- History, edits, sending -----

    @Transactional(readOnly = true)
    public List<Reminder> list() {
        return reminders.findAllWithDetails();
    }

    @Transactional(readOnly = true)
    public Reminder get(Long id) {
        return Ownership.require(reminders.findWithDetails(id), current);
    }

    public Reminder edit(Long id, String bodyEn, String bodySw, String locale) {
        Reminder r = get(id);
        r.edit(bodyEn.strip(), bodySw.strip(), locale);
        return r;
    }

    /** The landlord says they sent it (from their own phone). */
    public Reminder markSent(Long id) {
        Reminder r = get(id);
        if (!r.isSent()) {
            r.markSent(clock.instant(), Reminder.VIA_MANUAL);
        }
        return r;
    }

    /**
     * Email the reminder to the tenant from the app's no-reply address, with replies going to the landlord.
     *
     * @throws NoEmailException when the tenant has no email address
     * @throws MailFailedException when the email provider refused or could not be reached (nothing is recorded)
     */
    public Reminder sendByEmail(Long id) {
        Reminder r = get(id);
        if (r.isSent()) {
            return r;
        }
        String to = r.getTenant().getEmail();
        if (to == null || to.isBlank()) {
            throw new NoEmailException();
        }
        if (!mailer.isLive()) { // the log-only mailer would record a send that never happened
            throw new MailFailedException("mail.error.notConfigured", "No email provider configured", null);
        }
        LandlordPrincipal me = principal();
        if (landlordRepo.findById(me.id()).map(Landlord::isDemo).orElse(true)) { // demo data must never reach a real inbox
            throw new MailFailedException("mail.error.demo", "Demo accounts don't send email", null);
        }
        mailer.send(emails.reminder(r, me.fullName(), me.email()));
        r.markSent(clock.instant(), Reminder.VIA_EMAIL);
        return r;
    }

    public void delete(Long id) {
        reminders.delete(get(id));
    }

    // ----- Helpers -----

    private Tenant tenantFor(MaintenanceRequest m) {
        if (m.getTenant() != null) {
            return m.getTenant();
        }
        return leaseRepo.findActiveByUnit(m.getUnit().getId()).map(Lease::getTenant).orElse(null);
    }

    /** "Sinza Plaza, frame F2" / "Sinza Plaza, fremu F2" / "Shamba la Kibaha, plot 3"; a whole house is just its name. */
    static String place(Unit u, boolean swahili) {
        String property = u.getProperty().getName();
        if (u.isWhole()) {
            return property;
        }
        String kind = switch (u.getKind()) {
            case FRAME -> swahili ? "fremu" : "frame";
            case PLOT -> swahili ? "kiwanja" : "plot";
            default -> swahili ? "chumba" : "room";
        };
        return property + ", " + kind + " " + u.getLabel();
    }

    static String firstName(Tenant t) {
        return t.getFullName().strip().split("\\s+")[0];
    }

    private static String landlordName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof LandlordPrincipal p ? p.fullName() : "";
    }

    private static LandlordPrincipal principal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LandlordPrincipal p) {
            return p;
        }
        throw new IllegalStateException("No signed-in landlord");
    }
}
