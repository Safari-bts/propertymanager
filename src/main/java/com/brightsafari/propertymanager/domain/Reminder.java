package com.brightsafari.propertymanager.domain;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A message to a tenant in English and Kiswahili. Either the landlord drafts it (usually with Claude), reviews it and
 * sends it from their own phone or by email; or the app emails it by itself ({@code automatic}).
 */
@Entity
@Table(name = "reminders")
public class Reminder extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id")
    private Lease lease;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "maintenance_request_id")
    private MaintenanceRequest issue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ReminderTopic topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReminderTone tone;

    /** The language the tenant will receive: "en" or "sw". */
    @Column(nullable = false, length = 5)
    private String locale;

    @Column(name = "amount_due", precision = 14, scale = 2)
    private BigDecimal amountDue;

    @Column(name = "body_en", nullable = false, columnDefinition = "text")
    private String bodyEn;

    @Column(name = "body_sw", nullable = false, columnDefinition = "text")
    private String bodySw;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReminderSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReminderStatus status = ReminderStatus.DRAFT;

    @Column(name = "sent_at")
    private Instant sentAt;

    /** How it went out: MANUAL (from the landlord's phone) or EMAIL (sent by the app). */
    @Column(name = "sent_via", length = 10)
    private String sentVia;

    public static final String VIA_MANUAL = "MANUAL";
    public static final String VIA_EMAIL = "EMAIL";

    /** Sent by the app on its own. */
    @Column(nullable = false)
    private boolean automatic;

    protected Reminder() {}

    public Reminder(Tenant tenant, Lease lease, MaintenanceRequest issue, ReminderTopic topic, ReminderTone tone,
                    BigDecimal amountDue, String bodyEn, String bodySw, ReminderSource source) {
        this.tenant = tenant;
        this.lease = lease;
        this.issue = issue;
        this.topic = topic;
        this.tone = tone;
        this.locale = "en".equals(tenant.getPreferredLocale()) ? "en" : "sw";
        this.amountDue = amountDue;
        this.bodyEn = bodyEn;
        this.bodySw = bodySw;
        this.source = source;
    }

    /** The landlord's edits. A sent reminder is kept as it was sent. */
    public void edit(String bodyEn, String bodySw, String locale) {
        if (isSent()) {
            throw new IllegalStateException("A sent reminder cannot be changed");
        }
        this.bodyEn = bodyEn;
        this.bodySw = bodySw;
        this.locale = "en".equals(locale) ? "en" : "sw";
    }

    public void markSent(Instant when, String via) {
        this.status = ReminderStatus.SENT;
        this.sentAt = when;
        this.sentVia = via;
    }

    public boolean isSentByEmail() { return VIA_EMAIL.equals(sentVia); }

    public void markAutomatic() { this.automatic = true; }

    public boolean isAutomatic() { return automatic; }

    public boolean isSent() { return status == ReminderStatus.SENT; }

    /** The text in the language the tenant will receive. */
    public String getBody() { return "en".equals(locale) ? bodyEn : bodySw; }

    public Tenant getTenant() { return tenant; }
    public Lease getLease() { return lease; }
    public MaintenanceRequest getIssue() { return issue; }
    public ReminderTopic getTopic() { return topic; }
    public ReminderTone getTone() { return tone; }
    public String getLocale() { return locale; }
    public BigDecimal getAmountDue() { return amountDue; }
    public String getBodyEn() { return bodyEn; }
    public String getBodySw() { return bodySw; }
    public ReminderSource getSource() { return source; }
    public ReminderStatus getStatus() { return status; }
    public Instant getSentAt() { return sentAt; }
    public String getSentVia() { return sentVia; }
}
