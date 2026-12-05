package com.brightsafari.propertymanager.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A renter (person or business) who leases units from the landlord. */
@Entity
@Table(name = "tenants")
public class Tenant extends LandlordOwnedEntity {

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(length = 150)
    private String email;

    @Column(name = "preferred_locale", nullable = false, length = 5)
    private String preferredLocale = "sw";

    @Column(length = 500)
    private String notes;

    protected Tenant() {}

    public Tenant(String fullName, String phone, String email, String preferredLocale, String notes) {
        update(fullName, phone, email, preferredLocale, notes);
    }

    public final void update(String fullName, String phone, String email, String preferredLocale, String notes) {
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.preferredLocale = preferredLocale;
        this.notes = notes;
    }

    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getPreferredLocale() { return preferredLocale; }
    public String getNotes() { return notes; }

    /** "Neema Joseph" → "NJ" for avatars. */
    public String getInitials() {
        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + last).toUpperCase();
    }
}
