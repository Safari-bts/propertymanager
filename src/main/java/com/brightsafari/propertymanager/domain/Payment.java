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

/** Money received against a lease, with the mobile-money or bank reference for reconciliation. */
@Entity
@Table(name = "payments")
public class Payment extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lease_id", nullable = false, updatable = false)
    private Lease lease;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private PaymentMethod method;

    @Column(length = 60)
    private String reference;

    @Column(length = 255)
    private String notes;

    protected Payment() {}

    public Payment(Lease lease, BigDecimal amount, LocalDate paidOn, PaymentMethod method, String reference, String notes) {
        this.lease = lease;
        this.amount = amount;
        this.paidOn = paidOn;
        this.method = method;
        this.reference = reference;
        this.notes = notes;
    }

    public Lease getLease() { return lease; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getPaidOn() { return paidOn; }
    public PaymentMethod getMethod() { return method; }
    public String getReference() { return reference; }
    public String getNotes() { return notes; }
}
