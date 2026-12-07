package com.brightsafari.propertymanager.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A landlord account: the SaaS customer. Not itself landlord-scoped (it is the scope). */
@Entity
@Table(name = "landlords")
public class Landlord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(length = 30)
    private String phone;

    @Column(name = "preferred_locale", nullable = false, length = 5)
    private String preferredLocale = "en";

    @Column(nullable = false, length = 3)
    private String currency = "TZS";

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    /** When the landlord entered the code we emailed them; null until then. */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** Set by an admin: the landlord can't sign in until reactivated. Their data is kept. */
    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_reason", length = 200)
    private String suspendedReason;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** Filled with invented data by an admin; can be wiped and refilled, and never sends email. */
    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    protected Landlord() {}

    public Landlord(String email, String passwordHash, String fullName, String phone, String preferredLocale) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.phone = phone;
        this.preferredLocale = preferredLocale;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getPreferredLocale() { return preferredLocale; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public boolean isEmailVerified() { return emailVerifiedAt != null; }

    public Instant getSuspendedAt() { return suspendedAt; }
    public String getSuspendedReason() { return suspendedReason; }
    public boolean isSuspended() { return suspendedAt != null; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public boolean isDemo() { return demo; }

    public void markDemo() { this.demo = true; }

    public void changePasswordHash(String hash) { this.passwordHash = hash; }

    public void suspend(Instant when, String reason) {
        this.suspendedAt = when;
        this.suspendedReason = reason;
    }

    public void reactivate() {
        this.suspendedAt = null;
        this.suspendedReason = null;
    }

    public void markEmailVerified(Instant when) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = when;
        }
    }
}
