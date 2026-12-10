package com.brightsafari.propertymanager.bills;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.brightsafari.propertymanager.domain.LandlordOwnedEntity;
import com.brightsafari.propertymanager.domain.Property;

/** Something the landlord has to pay, once or again and again (land rent, property tax, insurance...). */
@Entity
@Table(name = "bills")
public class Bill extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "property_id")
    private Property property;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private BillKind kind;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    /** Null once a one-off bill is paid. */
    @Column(name = "next_due_on")
    private LocalDate nextDueOn;

    /** The day of the month it falls on, so a bill due on the 31st returns to the 31st after February. */
    @Column(name = "anchor_day", nullable = false)
    private int anchorDay;

    /** 0 = once; otherwise 1, 3, 6 or 12. */
    @Column(name = "repeat_months", nullable = false)
    private int repeatMonths;

    protected Bill() {}

    public Bill(LocalDate firstDue) {
        setDue(firstDue);
    }

    public final void update(Property property, BillKind kind, String title, BigDecimal amount, LocalDate dueOn,
                             int repeatMonths) {
        this.property = property;
        this.kind = kind;
        this.title = title;
        this.amount = amount;
        this.repeatMonths = repeatMonths;
        if (!dueOn.equals(nextDueOn)) {
            setDue(dueOn);
        }
    }

    private void setDue(LocalDate due) {
        nextDueOn = due;
        anchorDay = due.getDayOfMonth();
    }

    /** After a payment: on to the next due date, or finished if it is paid only once. */
    void advance() {
        if (repeatMonths == 0) {
            nextDueOn = null;
        } else {
            YearMonth m = YearMonth.from(nextDueOn).plusMonths(repeatMonths);
            nextDueOn = m.atDay(Math.min(anchorDay, m.lengthOfMonth()));
        }
    }

    /** A payment was recorded by mistake: the date it settled is due again. */
    void reopen(LocalDate dueOn) {
        nextDueOn = dueOn;
    }

    public Property getProperty() { return property; }
    public BillKind getKind() { return kind; }
    public String getTitle() { return title; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getNextDueOn() { return nextDueOn; }
    public int getRepeatMonths() { return repeatMonths; }
    public boolean isFinished() { return nextDueOn == null; }
}
