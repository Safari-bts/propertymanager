package com.brightsafari.propertymanager.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A 6-digit code emailed to a landlord. Only its hash is stored; it expires and allows a few attempts. */
@Entity
@Table(name = "email_codes")
public class EmailCode {

    public static final String VERIFY = "VERIFY";
    public static final String RESET = "RESET";
    public static final String SIGNIN = "SIGNIN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "landlord_id", nullable = false, updatable = false)
    private Long landlordId;

    /** VERIFY (sign-up), RESET (forgot password) or SIGNIN (an admin's two-step sign-in). */
    @Column(nullable = false, length = 10, updatable = false)
    private String purpose = VERIFY;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private short attempts;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EmailCode() {}

    public EmailCode(Long landlordId, String codeHash, Instant createdAt, Instant expiresAt) {
        this.landlordId = landlordId;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public EmailCode(Long landlordId, String purpose, String codeHash, Instant createdAt, Instant expiresAt) {
        this(landlordId, codeHash, createdAt, expiresAt);
        this.purpose = purpose;
    }

    public String getPurpose() { return purpose; }

    public void countAttempt() { attempts++; }
    public void markUsed(Instant when) { usedAt = when; }

    public boolean isUsable(Instant now, int maxAttempts) {
        return usedAt == null && now.isBefore(expiresAt) && attempts < maxAttempts;
    }

    public Long getId() { return id; }
    public Long getLandlordId() { return landlordId; }
    public String getCodeHash() { return codeHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
    public Instant getUsedAt() { return usedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
