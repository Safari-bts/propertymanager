package com.brightsafari.propertymanager.admin;

import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootVersion;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.AdminAccess;
import com.brightsafari.propertymanager.account.EmailVerificationService;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * The admin centre: platform totals, the landlord accounts, account actions, switches, system health and
 * the audit log.
 *
 * <p>Totals are read with plain SQL across all landlords, on purpose: the usual per-landlord isolation is for
 * landlords' own pages, and these queries only run behind the ADMIN role. They return counts and account
 * details, never tenants' names, phone numbers or messages.
 */
@Service
@Transactional
public class AdminService {

    /** Render's free PostgreSQL limit, shown next to the database size. */
    static final long FREE_DB_BYTES = 1024L * 1024 * 1024;
    /** Resend free plan limits. */
    public static final int EMAILS_PER_DAY = 100;
    public static final int EMAILS_PER_MONTH = 3000;

    public record Overview(long landlords, long verified, long unverified, long suspended, long new7, long new30,
                           long active7, long properties, long units, long tenants, long activeLeases, long openIssues,
                           long paymentsThisMonth, BigDecimal rentThisMonth, long drafts30, long byClaude30,
                           long byTemplate30, long sent30, long emailed30, long emailsToday, long emailsThisMonth,
                           List<LandlordRow> newest) {

        public int claudeShare() {
            return drafts30 == 0 ? 0 : (int) Math.round(100.0 * byClaude30 / drafts30);
        }
    }

    public record LandlordRow(long id, String fullName, String email, Instant createdAt, Instant verifiedAt,
                              Instant suspendedAt, Instant lastLoginAt, long properties, long units, long tenants,
                              long activeLeases, boolean admin, boolean demo) {

        public boolean verified() { return verifiedAt != null; }
        public boolean suspended() { return suspendedAt != null; }

        public String initials() {
            String[] parts = fullName.strip().split("\\s+");
            String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
            return (parts[0].substring(0, 1) + last).toUpperCase(Locale.ROOT);
        }
    }

    public record LandlordDetail(LandlordRow row, String phone, String preferredLocale, String suspendedReason,
                                 long payments, BigDecimal paymentsTotal, long reminders, long emailed, long openIssues,
                                 List<AuditRow> history) {}

    public record AuditRow(Instant at, String adminEmail, String action, Long targetId, String targetName,
                           String detail) {}

    public record SystemInfo(boolean claudeKeySet, String model, boolean aiEnabled, boolean emailLive,
                             String fromAddress, int admins, String dbVersion, long dbBytes, String schemaVersion,
                             String javaVersion, String springBootVersion, String profiles, Instant startedAt,
                             long memoryUsedMb, long memoryMaxMb) {

        public int dbPercent() { return (int) Math.min(100, Math.round(100.0 * dbBytes / FREE_DB_BYTES)); }

        public String uptime() {
            Duration d = Duration.between(startedAt, Instant.now());
            return d.toDays() > 0 ? d.toDays() + "d " + d.toHoursPart() + "h" : d.toHours() + "h " + d.toMinutesPart() + "m";
        }
    }

    private static final String ROW_SQL = """
            SELECT l.id, l.full_name, l.email, l.created_at, l.email_verified_at, l.suspended_at, l.last_login_at, l.is_demo,
                   (SELECT count(*) FROM properties p WHERE p.landlord_id = l.id) AS properties,
                   (SELECT count(*) FROM units u WHERE u.landlord_id = l.id) AS units,
                   (SELECT count(*) FROM tenants t WHERE t.landlord_id = l.id) AS tenants,
                   (SELECT count(*) FROM leases x WHERE x.landlord_id = l.id AND x.status = 'ACTIVE') AS leases
            FROM landlords l
            """;

    private final JdbcTemplate jdbc;
    private final LandlordRepository landlords;
    private final EmailVerificationService verification;
    private final AppSettings settings;
    private final AdminAccess admins;
    private final Mailer mailer;
    private final Environment env;
    private final Clock clock;
    private final String model;
    private final String fromAddress;

    public AdminService(JdbcTemplate jdbc, LandlordRepository landlords, EmailVerificationService verification,
                        AppSettings settings, AdminAccess admins, Mailer mailer, Environment env, Clock clock,
                        @Value("${app.ai.model:claude-opus-5-5}") String model,
                        @Value("${app.mail.from-address:}") String fromAddress) {
        this.jdbc = jdbc;
        this.landlords = landlords;
        this.verification = verification;
        this.settings = settings;
        this.admins = admins;
        this.mailer = mailer;
        this.env = env;
        this.clock = clock;
        this.model = model;
        this.fromAddress = fromAddress;
    }

    // ----- Reading -----

    @Transactional(readOnly = true)
    public Overview overview() {
        Instant now = clock.instant();
        Timestamp d7 = ts(now.minus(7, ChronoUnit.DAYS));
        Timestamp d30 = ts(now.minus(30, ChronoUnit.DAYS));
        // Resend counts by UTC calendar day and month.
        LocalDate todayUtc = LocalDate.ofInstant(now, ZoneOffset.UTC);
        Timestamp dayStart = ts(todayUtc.atStartOfDay(ZoneOffset.UTC).toInstant());
        Timestamp monthStart = ts(todayUtc.withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        LocalDate monthEat = LocalDate.ofInstant(now, com.brightsafari.propertymanager.config.ClockConfig.EAT).withDayOfMonth(1);

        return jdbc.queryForObject("""
                SELECT
                  (SELECT count(*) FROM landlords),
                  (SELECT count(*) FROM landlords WHERE email_verified_at IS NOT NULL),
                  (SELECT count(*) FROM landlords WHERE email_verified_at IS NULL),
                  (SELECT count(*) FROM landlords WHERE suspended_at IS NOT NULL),
                  (SELECT count(*) FROM landlords WHERE created_at >= ?),
                  (SELECT count(*) FROM landlords WHERE created_at >= ?),
                  (SELECT count(*) FROM landlords WHERE last_login_at >= ?),
                  (SELECT count(*) FROM properties),
                  (SELECT count(*) FROM units),
                  (SELECT count(*) FROM tenants),
                  (SELECT count(*) FROM leases WHERE status = 'ACTIVE'),
                  (SELECT count(*) FROM maintenance_requests WHERE status <> 'RESOLVED'),
                  (SELECT count(*) FROM payments WHERE paid_on >= ?),
                  (SELECT coalesce(sum(amount), 0) FROM payments WHERE paid_on >= ?),
                  (SELECT count(*) FROM reminders WHERE created_at >= ?),
                  (SELECT count(*) FROM reminders WHERE created_at >= ? AND source = 'CLAUDE'),
                  (SELECT count(*) FROM reminders WHERE created_at >= ? AND source = 'TEMPLATE'),
                  (SELECT count(*) FROM reminders WHERE sent_at >= ?),
                  (SELECT count(*) FROM reminders WHERE sent_at >= ? AND sent_via = 'EMAIL'),
                  (SELECT count(*) FROM email_codes WHERE created_at >= ?)
                    + (SELECT count(*) FROM reminders WHERE sent_via = 'EMAIL' AND sent_at >= ?),
                  (SELECT count(*) FROM email_codes WHERE created_at >= ?)
                    + (SELECT count(*) FROM reminders WHERE sent_via = 'EMAIL' AND sent_at >= ?)
                """, (rs, i) -> new Overview(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5),
                        rs.getLong(6), rs.getLong(7), rs.getLong(8), rs.getLong(9), rs.getLong(10), rs.getLong(11),
                        rs.getLong(12), rs.getLong(13), rs.getBigDecimal(14), rs.getLong(15), rs.getLong(16),
                        rs.getLong(17), rs.getLong(18), rs.getLong(19), rs.getLong(20), rs.getLong(21),
                        landlords("", "all", 5)),
                d7, d30, d7, monthEat, monthEat, d30, d30, d30, d30, d30, dayStart, dayStart, monthStart, monthStart);
    }

    /** Accounts, newest first. {@code show}: all, unverified or suspended. */
    @Transactional(readOnly = true)
    public List<LandlordRow> landlords(String q, String show, int limit) {
        String term = q == null ? "" : q.strip().toLowerCase(Locale.ROOT);
        String like = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        String filter = switch (show == null ? "" : show) {
            case "unverified" -> " AND l.email_verified_at IS NULL";
            case "suspended" -> " AND l.suspended_at IS NOT NULL";
            case "demo" -> " AND l.is_demo";
            default -> "";
        };
        return jdbc.query(ROW_SQL + " WHERE (? = '' OR lower(l.full_name) LIKE ? OR lower(l.email) LIKE ?)" + filter
                + " ORDER BY l.created_at DESC, l.id DESC LIMIT ?", rowMapper(), term, like, like, limit);
    }

    @Transactional(readOnly = true)
    public Optional<LandlordDetail> landlord(long id) {
        List<LandlordRow> rows = jdbc.query(ROW_SQL + " WHERE l.id = ?", rowMapper(), id);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(jdbc.queryForObject("""
                SELECT l.phone, l.preferred_locale, l.suspended_reason,
                  (SELECT count(*) FROM payments WHERE landlord_id = l.id),
                  (SELECT coalesce(sum(amount), 0) FROM payments WHERE landlord_id = l.id),
                  (SELECT count(*) FROM reminders WHERE landlord_id = l.id),
                  (SELECT count(*) FROM reminders WHERE landlord_id = l.id AND sent_via = 'EMAIL'),
                  (SELECT count(*) FROM maintenance_requests WHERE landlord_id = l.id AND status <> 'RESOLVED')
                FROM landlords l WHERE l.id = ?""",
                (rs, i) -> new LandlordDetail(rows.getFirst(), rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getLong(4), rs.getBigDecimal(5), rs.getLong(6), rs.getLong(7), rs.getLong(8),
                        audit(id, 20)), id));
    }

    /** The latest admin actions, optionally only those on one landlord. */
    @Transactional(readOnly = true)
    public List<AuditRow> audit(Long landlordId, int limit) {
        return jdbc.query("""
                SELECT a.created_at, a.admin_email, a.action, a.target_landlord_id, l.full_name, a.detail
                FROM admin_audit a LEFT JOIN landlords l ON l.id = a.target_landlord_id
                WHERE (?::bigint IS NULL OR a.target_landlord_id = ?::bigint)
                ORDER BY a.created_at DESC, a.id DESC LIMIT ?""",
                (rs, i) -> new AuditRow(rs.getTimestamp(1).toInstant(), rs.getString(2), rs.getString(3),
                        (Long) rs.getObject(4, Long.class), rs.getString(5), rs.getString(6)),
                landlordId, landlordId, limit);
    }

    /** The demo accounts, so the system page can offer to reset them. */
    @Transactional(readOnly = true)
    public List<LandlordRow> demoAccounts() {
        return landlords("", "demo", 5);
    }

    @Transactional(readOnly = true)
    public SystemInfo system() {
        String key = System.getenv("ANTHROPIC_API_KEY");
        Runtime rt = Runtime.getRuntime();
        String[] profiles = env.getActiveProfiles();
        return new SystemInfo(key != null && !key.isBlank(), model, settings.aiEnabled(), mailer.isLive(), fromAddress,
                admins.count(),
                jdbc.queryForObject("SHOW server_version", String.class),
                jdbc.queryForObject("SELECT pg_database_size(current_database())", Long.class),
                jdbc.query("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1",
                        rs -> rs.next() ? rs.getString(1) : "—"),
                Runtime.version().toString(), SpringBootVersion.getVersion(),
                profiles.length == 0 ? "default" : String.join(", ", Arrays.asList(profiles)),
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()),
                (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024), rt.maxMemory() / (1024 * 1024));
    }

    // ----- Account actions (each one is written to the audit log) -----

    public void suspend(LandlordPrincipal admin, long id, String reason) {
        Landlord l = find(id);
        if (l.getId().equals(admin.id())) {
            throw new AdminRuleException("admin.rule.notYourself");
        }
        if (admins.isAdmin(l.getEmail())) {
            throw new AdminRuleException("admin.rule.notAdmin");
        }
        if (l.isSuspended()) {
            return;
        }
        String why = reason == null ? "" : reason.strip();
        if (why.length() > 200) {
            why = why.substring(0, 200);
        }
        l.suspend(clock.instant(), why.isEmpty() ? null : why);
        log(admin, "SUSPEND", id, why.isEmpty() ? null : why);
    }

    public void reactivate(LandlordPrincipal admin, long id) {
        Landlord l = find(id);
        if (!l.isSuspended()) {
            return;
        }
        l.reactivate();
        log(admin, "REACTIVATE", id, null);
    }

    /** For a landlord who can't receive the code (e.g. a typo-free address that bounces); confirmed out of band. */
    public void markVerified(LandlordPrincipal admin, long id) {
        Landlord l = find(id);
        if (l.isEmailVerified()) {
            return;
        }
        l.markEmailVerified(clock.instant());
        log(admin, "MARK_VERIFIED", id, null);
    }

    /** Emails a fresh sign-up code. Returns false if one was sent less than a minute ago. */
    public boolean sendCode(LandlordPrincipal admin, long id) {
        Landlord l = find(id);
        if (l.isEmailVerified()) {
            return true;
        }
        EmailVerificationService.Sent sent = verification.sendCode(id);
        if (sent == EmailVerificationService.Sent.TOO_SOON) {
            return false;
        }
        log(admin, "SEND_CODE", id, null);
        return true;
    }

    public void saveSettings(LandlordPrincipal admin, boolean signupsOpen, boolean aiEnabled, String announcementEn,
                             String announcementSw) {
        boolean wasOpen = settings.signupsOpen();
        boolean wasAi = settings.aiEnabled();
        String oldEn = settings.announcementEn();
        String oldSw = settings.announcementSw();
        settings.save(signupsOpen, aiEnabled, announcementEn, announcementSw);
        if (wasOpen != signupsOpen) {
            log(admin, signupsOpen ? "SIGNUPS_OPENED" : "SIGNUPS_PAUSED", null, null);
        }
        if (wasAi != aiEnabled) {
            log(admin, aiEnabled ? "AI_ON" : "AI_OFF", null, null);
        }
        if (!oldEn.equals(settings.announcementEn()) || !oldSw.equals(settings.announcementSw())) {
            String text = settings.announcementEn().isEmpty() ? settings.announcementSw() : settings.announcementEn();
            log(admin, text.isEmpty() ? "ANNOUNCEMENT_CLEARED" : "ANNOUNCEMENT_SET", null,
                    text.length() > 200 ? text.substring(0, 200) : text);
        }
    }

    // ----- Helpers -----

    private Landlord find(long id) {
        return landlords.findById(id).orElseThrow(() -> new AdminRuleException("admin.rule.notFound"));
    }

    private void log(LandlordPrincipal admin, String action, Long target, String detail) {
        jdbc.update("INSERT INTO admin_audit (admin_id, admin_email, action, target_landlord_id, detail) VALUES (?, ?, ?, ?, ?)",
                admin.id(), admin.email(), action, target, detail);
    }

    private RowMapper<LandlordRow> rowMapper() {
        return (ResultSet rs, int i) -> new LandlordRow(rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                instant(rs, "created_at"), instant(rs, "email_verified_at"), instant(rs, "suspended_at"),
                instant(rs, "last_login_at"), rs.getLong("properties"), rs.getLong("units"), rs.getLong("tenants"),
                rs.getLong("leases"), admins.isAdmin(rs.getString("email")), rs.getBoolean("is_demo"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    private static Timestamp ts(Instant i) {
        return Timestamp.from(i);
    }
}
