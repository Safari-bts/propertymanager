package com.brightsafari.propertymanager.bills;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.brightsafari.propertymanager.domain.LandlordOwnedEntity;

/** One payment of a bill, and the due date it settled. */
@Entity
@Table(name = "bill_payments")
public class BillPayment extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bill_id", nullable = false)
    private Bill bill;

    @Column(name = "due_on", nullable = false)
    private LocalDate dueOn;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(length = 60)
    private String reference;

    protected BillPayment() {}

    BillPayment(Bill bill, LocalDate dueOn, LocalDate paidOn, BigDecimal amount, String reference) {
        this.bill = bill;
        this.dueOn = dueOn;
        this.paidOn = paidOn;
        this.amount = amount;
        this.reference = reference;
    }

    public LocalDate getDueOn() { return dueOn; }
    public LocalDate getPaidOn() { return paidOn; }
    public BigDecimal getAmount() { return amount; }
    public String getReference() { return reference; }
}
