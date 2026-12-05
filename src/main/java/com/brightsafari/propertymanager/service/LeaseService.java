package com.brightsafari.propertymanager.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.LeaseStatus;
import com.brightsafari.propertymanager.domain.Payment;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.LeaseRepository;
import com.brightsafari.propertymanager.repository.PaymentRepository;
import com.brightsafari.propertymanager.repository.TenantRepository;
import com.brightsafari.propertymanager.repository.UnitRepository;
import com.brightsafari.propertymanager.web.form.LeaseForm;
import com.brightsafari.propertymanager.web.form.PaymentForm;

/** Leases and the payments against them, for the signed-in landlord only. */
@Service
@Transactional
public class LeaseService {

    private final LeaseRepository leases;
    private final PaymentRepository payments;
    private final UnitRepository units;
    private final TenantRepository tenants;
    private final CurrentLandlordResolver current;
    private final Clock clock;

    public LeaseService(LeaseRepository leases, PaymentRepository payments, UnitRepository units,
                        TenantRepository tenants, CurrentLandlordResolver current, Clock clock) {
        this.leases = leases;
        this.payments = payments;
        this.units = units;
        this.tenants = tenants;
        this.current = current;
        this.clock = clock;
    }

    /** The space already has an active lease. */
    public static class SpaceTakenException extends RuntimeException {}

    /** No rent typed and the space has no usual rent. */
    public static class MissingRentException extends RuntimeException {}

    /** A lease with where it stands today. */
    public record LeaseRow(Lease lease, RentStanding standing) {}

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Transactional(readOnly = true)
    public List<LeaseRow> list() {
        Map<Long, BigDecimal> paid = totals();
        LocalDate today = today();
        return leases.findAllWithDetails().stream()
                .map(l -> new LeaseRow(l, standing(l, paid.get(l.getId()), today)))
                .sorted(Comparator.comparing((LeaseRow r) -> r.lease().getStatus())
                        .thenComparing(r -> urgency(r.standing().status()))
                        .thenComparing(r -> -r.standing().daysLate()))
                .toList();
    }

    /** Most urgent first: overdue, then due soon, then paid ahead, then settled. */
    static int urgency(RentStanding.Status s) {
        return switch (s) {
            case OVERDUE -> 0;
            case DUE_SOON -> 1;
            case PAID -> 2;
            case SETTLED -> 3;
        };
    }

    /** Only the active leases, with standing: the basis of arrears and the dashboard. */
    @Transactional(readOnly = true)
    public List<LeaseRow> active() {
        return list().stream().filter(r -> r.lease().isActive()).toList();
    }

    @Transactional(readOnly = true)
    public Lease get(Long id) {
        return Ownership.require(leases.findWithDetails(id), current);
    }

    @Transactional(readOnly = true)
    public RentStanding standing(Lease lease) {
        return standing(lease, payments.totalForLease(lease.getId()), today());
    }

    static RentStanding standing(Lease l, BigDecimal paid, LocalDate today) {
        return RentStanding.of(l.getStartDate(), l.getEndDate(), l.getMonthlyRent(), l.getCycleMonths(), paid, today);
    }

    private Map<Long, BigDecimal> totals() {
        return payments.totalsByLease().stream()
                .collect(Collectors.toMap(PaymentRepository.LeaseTotal::leaseId, PaymentRepository.LeaseTotal::total));
    }

    /** Spaces with no active lease, for the "new lease" picker. */
    @Transactional(readOnly = true)
    public List<Unit> vacantSpaces() {
        Set<Long> taken = new HashSet<>(leases.activeUnitIds());
        return units.findAllWithProperty().stream().filter(u -> !taken.contains(u.getId())).toList();
    }

    /** Vacant spaces, plus the one already chosen in a form being shown again (so its error is visible). */
    @Transactional(readOnly = true)
    public List<Unit> vacantSpaces(Long chosenUnitId) {
        List<Unit> vacant = vacantSpaces();
        if (chosenUnitId == null || vacant.stream().anyMatch(u -> u.getId().equals(chosenUnitId))) {
            return vacant;
        }
        return units.findAllWithProperty().stream()
                .filter(u -> vacant.contains(u) || u.getId().equals(chosenUnitId))
                .toList();
    }

    public Lease create(LeaseForm f) {
        Unit unit = Ownership.require(units.findById(f.getUnitId()), current);
        Tenant tenant = Ownership.require(tenants.findById(f.getTenantId()), current);
        if (leases.existsByUnitIdAndStatus(unit.getId(), LeaseStatus.ACTIVE)) {
            throw new SpaceTakenException();
        }
        BigDecimal rent = f.getMonthlyRent() != null ? f.getMonthlyRent() : unit.getDefaultRent();
        if (rent == null || rent.signum() <= 0) {
            throw new MissingRentException();
        }
        Lease lease = leases.save(new Lease(unit, tenant, f.getStartDate(), f.getEndDate(), rent,
                f.getCycleMonths(), f.getDeposit()));
        if (f.getUpfrontAmount() != null) {
            payments.save(new Payment(lease, f.getUpfrontAmount(), f.getStartDate().isAfter(today()) ? today() : f.getStartDate(),
                    f.getUpfrontMethod(), blankToNull(f.getUpfrontReference()), null));
        }
        return lease;
    }

    /** Ends a lease; the last day defaults to today. Money owed up to then stays owed. */
    public void end(Long id, LocalDate lastDay) {
        Lease l = get(id);
        LocalDate day = lastDay != null ? lastDay : today();
        if (day.isBefore(l.getStartDate())) {
            day = l.getStartDate();
        }
        l.end(day);
    }

    // ---------- Payments ----------

    @Transactional(readOnly = true)
    public List<Payment> payments(Long leaseId) {
        get(leaseId);
        return payments.findByLeaseIdOrderByPaidOnDescIdDesc(leaseId);
    }

    public Payment recordPayment(Long leaseId, PaymentForm f) {
        Lease l = get(leaseId);
        return payments.save(new Payment(l, f.getAmount(), f.getPaidOn(), f.getMethod(),
                blankToNull(f.getReference()), blankToNull(f.getNotes())));
    }

    public void deletePayment(Long leaseId, Long paymentId) {
        Payment p = Ownership.require(payments.findById(paymentId), current);
        if (!p.getLease().getId().equals(leaseId)) {
            throw new NotFoundException();
        }
        payments.delete(p);
    }

    @Transactional(readOnly = true)
    public List<Payment> allPayments() {
        return payments.findAllWithDetails();
    }

    @Transactional(readOnly = true)
    public long activeCount() {
        return leases.countByStatus(LeaseStatus.ACTIVE);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
