package com.brightsafari.propertymanager.bills;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import com.brightsafari.propertymanager.service.Ownership;

/** The landlord's own bills: what is due, and recording that it was paid. */
@Service
@Transactional
public class BillService {

    /** A bill is "due soon" this many days before its date, as with tenants' rent. */
    public static final int DUE_SOON_DAYS = 30;

    /** A bill with the days until it is due (negative when late). */
    public record BillRow(Bill bill, long daysLeft) {
        public boolean isFinished() { return bill.isFinished(); }
        public boolean isOverdue() { return !bill.isFinished() && daysLeft < 0; }
        public boolean isDueSoon() { return !bill.isFinished() && daysLeft >= 0 && daysLeft <= DUE_SOON_DAYS; }
        public long getDaysLate() { return -daysLeft; }
    }

    private final BillRepository bills;
    private final BillPaymentRepository payments;
    private final PropertyRepository properties;
    private final CurrentLandlordResolver current;
    private final Clock clock;

    public BillService(BillRepository bills, BillPaymentRepository payments, PropertyRepository properties,
                       CurrentLandlordResolver current, Clock clock) {
        this.bills = bills;
        this.payments = payments;
        this.properties = properties;
        this.current = current;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Transactional(readOnly = true)
    public List<BillRow> list() {
        LocalDate today = today();
        return bills.findAllWithProperty().stream().map(b -> row(b, today)).toList();
    }

    /** Late bills and those due within 30 days, soonest first. */
    @Transactional(readOnly = true)
    public List<BillRow> needAttention() {
        return list().stream().filter(r -> r.isOverdue() || r.isDueSoon()).toList();
    }

    @Transactional(readOnly = true)
    public BillRow get(Long id) {
        return row(Ownership.require(bills.findWithProperty(id), current), today());
    }

    @Transactional(readOnly = true)
    public List<BillPayment> payments(Long id) {
        get(id);
        return payments.findByBillIdOrderByIdDesc(id);
    }

    public Bill create(BillForm f) {
        Bill b = new Bill(f.getDueOn());
        apply(b, f);
        return bills.save(b);
    }

    public void update(Long id, BillForm f) {
        apply(locked(id), f);
    }

    public void delete(Long id) {
        Bill b = locked(id);
        payments.deleteAll(payments.findByBillIdOrderByIdDesc(id));
        payments.flush();
        bills.delete(b);
    }

    /**
     * Records that the bill due on {@code dueOn} was paid and moves it to its next date. Returns false, changing
     * nothing, if that date is no longer the one due (a double click, or an old page).
     */
    public boolean pay(Long id, LocalDate dueOn, LocalDate paidOn, BigDecimal amount, String reference) {
        Bill b = locked(id);
        if (b.isFinished() || !b.getNextDueOn().equals(dueOn)) {
            return false;
        }
        payments.save(new BillPayment(b, dueOn, paidOn, amount, reference == null || reference.isBlank() ? null : reference.strip()));
        b.advance();
        return true;
    }

    /** Removes the latest payment; the date it settled is due again. */
    public void undoLastPayment(Long id) {
        Bill b = locked(id);
        payments.findFirstByBillIdOrderByIdDesc(id).ifPresent(p -> {
            b.reopen(p.getDueOn());
            payments.delete(p);
        });
    }

    private void apply(Bill b, BillForm f) {
        Property p = f.getPropertyId() == null ? null : Ownership.require(properties.findById(f.getPropertyId()), current);
        b.update(p, f.getKind(), f.getTitle().strip(), f.getAmount(), f.getDueOn(), f.getRepeatMonths());
    }

    private Bill locked(Long id) {
        return Ownership.require(bills.findForUpdate(id), current);
    }

    private static BillRow row(Bill b, LocalDate today) {
        return new BillRow(b, b.isFinished() ? 0 : ChronoUnit.DAYS.between(today, b.getNextDueOn()));
    }
}
