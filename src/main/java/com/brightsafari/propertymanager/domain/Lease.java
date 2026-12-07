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

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A tenant renting a space. Rent is quoted per month but usually paid in advance for a cycle
 * of 1, 3, 6 or 12 months; what has been paid decides the "paid through" date (see RentStanding).
 */
@Entity
@Table(name = "leases")
public class Lease extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false, updatable = false)
    private Unit unit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "monthly_rent", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyRent;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "cycle_months", nullable = false)
    private Integer cycleMonths = 1;

    @Column(precision = 14, scale = 2)
    private BigDecimal deposit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LeaseStatus status = LeaseStatus.ACTIVE;

    protected Lease() {}

    public Lease(Unit unit, Tenant tenant, LocalDate startDate, LocalDate endDate,
                 BigDecimal monthlyRent, int cycleMonths, BigDecimal deposit) {
        this.unit = unit;
        this.tenant = tenant;
        this.startDate = startDate;
        this.endDate = endDate;
        this.monthlyRent = monthlyRent;
        this.cycleMonths = cycleMonths;
        this.deposit = deposit;
    }

    /** Ends the lease on the given day (the last day the tenant is responsible for). */
    public void end(LocalDate lastDay) {
        this.endDate = lastDay;
        this.status = LeaseStatus.ENDED;
    }

    public Unit getUnit() { return unit; }
    public Tenant getTenant() { return tenant; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public BigDecimal getMonthlyRent() { return monthlyRent; }
    public int getCycleMonths() { return cycleMonths; }
    public BigDecimal getDeposit() { return deposit; }
    public LeaseStatus getStatus() { return status; }

    public boolean isActive() {
        return status == LeaseStatus.ACTIVE;
    }

    /** Rent for one payment cycle, e.g. 6 × 400,000. */
    public BigDecimal getCycleAmount() {
        return monthlyRent.multiply(BigDecimal.valueOf(cycleMonths));
    }
}
