package com.brightsafari.propertymanager.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Where a lease stands, worked out from what has been paid. Built for how rent works in Tanzania:
 * tenants usually pay several months in advance, so instead of "due on the 5th of every month" we ask
 * "how far into the future has the money received paid for?".
 *
 * <ul>
 *   <li>Every full month's rent received moves {@code paidUntil} one month on from the start date.</li>
 *   <li>Money short of a full month is kept as {@code credit} towards the next month.</li>
 *   <li>Once {@code paidUntil} has passed, each month that has started is owed.</li>
 * </ul>
 *
 * Pure and deterministic ({@code today} is passed in) so it can be unit-tested exhaustively.
 */
public record RentStanding(
        Status status,
        /** First day NOT yet paid for (exclusive end of the covered period). */
        LocalDate paidUntil,
        /** Whole months covered by payments so far. */
        long monthsCovered,
        /** Amount received beyond the last full month, counted towards the next one. */
        BigDecimal credit,
        /** For OVERDUE: what is owed today. Otherwise zero. */
        BigDecimal owed,
        /** For OVERDUE: days since the paid period ran out. */
        long daysLate,
        /** For DUE_SOON / PAID: days until the paid period runs out. */
        long daysLeft,
        /** For DUE_SOON: the amount of the next payment (one cycle, less any credit). */
        BigDecimal nextAmount) {

    /** A lease is "due soon" when its paid period ends within this many days. */
    public static final int DUE_SOON_DAYS = 30;

    public enum Status {
        /** Paid well ahead. */
        PAID,
        /** Paid period ends within 30 days: time to ask for the next cycle. */
        DUE_SOON,
        /** Paid period has run out: money is owed. */
        OVERDUE,
        /** The lease has ended and everything up to its end was paid. */
        SETTLED
    }

    /** The last day that has been paid for, or null if nothing has been paid yet. */
    public LocalDate paidThrough() {
        return monthsCovered == 0 ? null : paidUntil.minusDays(1);
    }

    public static RentStanding of(LocalDate start, LocalDate end, BigDecimal monthlyRent, int cycleMonths,
                                  BigDecimal totalPaid, LocalDate today) {
        if (monthlyRent.signum() <= 0) {
            throw new IllegalArgumentException("monthly rent must be positive");
        }
        BigDecimal paid = totalPaid == null ? BigDecimal.ZERO : totalPaid;
        long covered = paid.divideToIntegralValue(monthlyRent).longValue();
        BigDecimal credit = paid.subtract(monthlyRent.multiply(BigDecimal.valueOf(covered)));
        LocalDate paidUntil = start.plusMonths(covered);

        // Lease ended (or will end) and the money covers it all.
        if (end != null && paidUntil.isAfter(end)) {
            return new RentStanding(Status.SETTLED, paidUntil, covered, credit, BigDecimal.ZERO, 0, 0, BigDecimal.ZERO);
        }

        // Rent only accrues up to the end of the lease.
        LocalDate horizon = end != null && end.isBefore(today) ? end : today;

        if (!paidUntil.isAfter(horizon)) {
            long monthsDue = monthsStarted(paidUntil, horizon);
            BigDecimal owed = monthlyRent.multiply(BigDecimal.valueOf(monthsDue)).subtract(credit).max(BigDecimal.ZERO);
            long daysLate = ChronoUnit.DAYS.between(paidUntil, today);
            return new RentStanding(Status.OVERDUE, paidUntil, covered, credit, owed, daysLate, 0, BigDecimal.ZERO);
        }

        long daysLeft = ChronoUnit.DAYS.between(today, paidUntil);
        if (daysLeft <= DUE_SOON_DAYS) {
            long months = cycleMonths;
            if (end != null) { // never ask for more months than the lease has left
                months = Math.min(months, monthsStarted(paidUntil, end));
            }
            BigDecimal next = monthlyRent.multiply(BigDecimal.valueOf(months)).subtract(credit).max(BigDecimal.ZERO);
            return new RentStanding(Status.DUE_SOON, paidUntil, covered, credit, BigDecimal.ZERO, 0, daysLeft, next);
        }
        return new RentStanding(Status.PAID, paidUntil, covered, credit, BigDecimal.ZERO, 0, daysLeft, BigDecimal.ZERO);
    }

    /** Number of monthly periods starting at {@code from} that have begun on or before {@code to}. */
    static long monthsStarted(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            return 0;
        }
        long m = ChronoUnit.MONTHS.between(from, to);
        // ChronoUnit counts whole months; the period starting at from.plusMonths(m) has begun too.
        while (!from.plusMonths(m + 1).isAfter(to)) {
            m++;
        }
        return m + 1;
    }
}
