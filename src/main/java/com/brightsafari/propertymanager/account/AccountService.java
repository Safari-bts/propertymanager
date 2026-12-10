package com.brightsafari.propertymanager.account;

import java.time.Clock;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.web.form.SignupForm;

/** Creates landlord accounts, and lets a landlord change their password, sign out everywhere or delete everything. */
@Service
public class AccountService {

    /** Raise when the terms or privacy policy change in a way landlords must agree to again. */
    public static final String TERMS_VERSION = "2026-12b";

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final LandlordRepository landlords;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;

    public AccountService(LandlordRepository landlords, PasswordEncoder passwordEncoder, JdbcTemplate jdbc,
                          Mailer mailer, Emails emails, Clock clock) {
        this.landlords = landlords;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
    }

    public static class EmailTakenException extends RuntimeException {
        public EmailTakenException() { super("Email already registered"); }
    }

    public enum Change { DONE, WRONG_PASSWORD, DEMO }

    @Transactional
    public Landlord register(SignupForm form, Locale locale) {
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);
        if (landlords.existsByEmailIgnoreCase(email)) {
            throw new EmailTakenException();
        }
        String lang = "sw".equals(locale.getLanguage()) ? "sw" : "en";
        Landlord landlord = new Landlord(email, passwordEncoder.encode(form.getPassword()),
                form.getFullName().trim(), blankToNull(form.getPhone()), lang);
        landlord.acceptTerms(clock.instant(), TERMS_VERSION);
        return landlords.save(landlord);
    }

    /** True if the password is this landlord's current one. */
    @Transactional(readOnly = true)
    public boolean passwordMatches(Long landlordId, String password) {
        return landlords.findById(landlordId)
                .map(l -> password != null && passwordEncoder.matches(password, l.getPasswordHash()))
                .orElse(false);
    }

    /**
     * Sets a new password after checking the current one. Every other session ends; returns the new session stamp
     * through {@link #stampOf} for the caller to keep this session.
     */
    @Transactional
    public Change changePassword(Long landlordId, String current, String newPassword) {
        Landlord l = landlords.findById(landlordId).orElseThrow();
        if (l.isDemo()) {
            return Change.DEMO;
        }
        if (current == null || !passwordEncoder.matches(current, l.getPasswordHash())) {
            return Change.WRONG_PASSWORD;
        }
        l.changePasswordHash(passwordEncoder.encode(newPassword), clock.instant());
        try {
            mailer.send(emails.passwordChanged(l));
        } catch (MailFailedException e) {
            log.warn("Password-changed email could not be sent: {}", e.getReasonKey());
        }
        return Change.DONE;
    }

    /** Ends every session of the account, on every device (this one included unless the caller renews it). */
    @Transactional
    public int endAllSessions(Long landlordId) {
        Landlord l = landlords.findById(landlordId).orElseThrow();
        l.endAllSessions();
        return l.getSessionStamp();
    }

    @Transactional(readOnly = true)
    public int stampOf(Long landlordId) {
        return landlords.findById(landlordId).orElseThrow().getSessionStamp();
    }

    /**
     * Deletes the account and every record in it, after checking the password. Demo accounts can't be deleted
     * (an admin manages them). A confirmation email is sent afterwards.
     */
    @Transactional
    public Change deleteAccount(Long landlordId, String password) {
        Landlord l = landlords.findById(landlordId).orElseThrow();
        if (l.isDemo()) {
            return Change.DEMO;
        }
        if (password == null || !passwordEncoder.matches(password, l.getPasswordHash())) {
            return Change.WRONG_PASSWORD;
        }
        String email = l.getEmail();
        String name = l.getFullName();
        String locale = l.getPreferredLocale();
        // Children first; leases refuse to lose their space or tenant while they exist.
        for (String table : new String[] {"bill_payments", "bills", "reminders", "payments", "maintenance_requests", "leases", "tenants",
                "units", "properties", "email_codes"}) {
            jdbc.update("DELETE FROM " + table + " WHERE landlord_id = ?", landlordId);
        }
        jdbc.update("DELETE FROM landlords WHERE id = ?", landlordId);
        log.info("Landlord account {} deleted by its owner", landlordId);
        try {
            mailer.send(emails.accountDeleted(email, name, locale));
        } catch (MailFailedException e) {
            log.warn("Account-deleted email could not be sent: {}", e.getReasonKey());
        }
        return Change.DONE;
    }

    /** Switches the morning email on or off. */
    @Transactional
    public void setDigest(Long landlordId, boolean on) {
        landlords.findById(landlordId).orElseThrow().setDigestEnabled(on);
    }

    /** Switches automatic reminders to the landlord's tenants on or off. */
    @Transactional
    public void setTenantReminders(Long landlordId, boolean on) {
        landlords.findById(landlordId).orElseThrow().setTenantRemindersEnabled(on);
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
