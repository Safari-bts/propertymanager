package com.brightsafari.propertymanager.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A repair issue on a space (e.g. "kitchen sink leaking"), tracked Open → In progress → Resolved. */
@Entity
@Table(name = "maintenance_requests")
public class MaintenanceRequest extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private MaintenanceCategory category = MaintenanceCategory.OTHER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MaintenancePriority priority = MaintenancePriority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private MaintenanceStatus status = MaintenanceStatus.OPEN;

    @Column(name = "reported_on", nullable = false)
    private LocalDate reportedOn;

    @Column(name = "resolved_on")
    private LocalDate resolvedOn;

    @Column(precision = 14, scale = 2)
    private BigDecimal cost;

    protected MaintenanceRequest() {}

    public MaintenanceRequest(Unit unit) {
        this.unit = unit;
    }

    public void update(Unit unit, Tenant tenant, String title, String description, MaintenanceCategory category,
                       MaintenancePriority priority, MaintenanceStatus status, LocalDate reportedOn,
                       LocalDate resolvedOn, BigDecimal cost) {
        this.unit = unit;
        this.tenant = tenant;
        this.title = title;
        this.description = description;
        this.category = category;
        this.priority = priority;
        this.status = status;
        this.reportedOn = reportedOn;
        // The database insists a resolved request has a date; default it to today.
        this.resolvedOn = status == MaintenanceStatus.RESOLVED ? (resolvedOn != null ? resolvedOn : LocalDate.now()) : null;
        this.cost = cost;
    }

    public Unit getUnit() { return unit; }
    public Tenant getTenant() { return tenant; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public MaintenanceCategory getCategory() { return category; }
    public MaintenancePriority getPriority() { return priority; }
    public MaintenanceStatus getStatus() { return status; }
    public LocalDate getReportedOn() { return reportedOn; }
    public LocalDate getResolvedOn() { return resolvedOn; }
    public BigDecimal getCost() { return cost; }

    public boolean isOpen() {
        return status != MaintenanceStatus.RESOLVED;
    }
}
