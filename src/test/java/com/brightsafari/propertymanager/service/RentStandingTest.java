package com.brightsafari.propertymanager.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.brightsafari.propertymanager.service.RentStanding.Status;

/** How far ahead a tenant has paid, and what they owe, under Tanzanian advance-payment practice. */
class RentStandingTest {

    static final BigDecimal RENT = new BigDecimal("400000");
    static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);

    static BigDecimal tzs(long amount) {
        return BigDecimal.valueOf(amount);
    }

    static RentStanding standing(BigDecimal paid, LocalDate today) {
        return RentStanding.of(JAN_1, null, RENT, 6, paid, today);
    }

    @Test
    void sixMonthsUpfrontIsPaidAheadUntilEndOfJune() {
        RentStanding s = standing(tzs(2_400_000), LocalDate.of(2026, 3, 10));
        assertThat(s.status()).isEqualTo(Status.PAID);
        assertThat(s.paidUntil()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(s.paidThrough()).isEqualTo(LocalDate.of(2026, 6, 30));
        assertThat(s.monthsCovered()).isEqualTo(6);
        assertThat(s.owed()).isEqualByComparingTo("0");
    }

    @Test
    void withinThirtyDaysOfRunningOutTheNextCycleIsDueSoon() {
        RentStanding s = standing(tzs(2_400_000), LocalDate.of(2026, 6, 15));
        assertThat(s.status()).isEqualTo(Status.DUE_SOON);
        assertThat(s.daysLeft()).isEqualTo(16);
        assertThat(s.nextAmount()).isEqualByComparingTo("2400000"); // the next 6 months
    }

    @Test
    void onceThePaidPeriodRunsOutTheStartedMonthIsOwed() {
        RentStanding s = standing(tzs(2_400_000), LocalDate.of(2026, 7, 5));
        assertThat(s.status()).isEqualTo(Status.OVERDUE);
        assertThat(s.owed()).isEqualByComparingTo("400000");
        assertThat(s.daysLate()).isEqualTo(4);
    }

    @Test
    void partPaymentsCountAsCreditTowardsWhatIsOwed() {
        // 6 months + 200,000 extra; on 2 Aug, July and August have both started.
        RentStanding s = standing(tzs(2_600_000), LocalDate.of(2026, 8, 2));
        assertThat(s.credit()).isEqualByComparingTo("200000");
        assertThat(s.owed()).isEqualByComparingTo("600000");
    }

    @Test
    void creditReducesTheNextPaymentToo() {
        RentStanding s = standing(tzs(2_600_000), LocalDate.of(2026, 6, 20));
        assertThat(s.status()).isEqualTo(Status.DUE_SOON);
        assertThat(s.nextAmount()).isEqualByComparingTo("2200000");
    }

    @Test
    void rentIsDueOnTheDayTheLeaseStarts() {
        RentStanding s = standing(BigDecimal.ZERO, JAN_1);
        assertThat(s.status()).isEqualTo(Status.OVERDUE);
        assertThat(s.owed()).isEqualByComparingTo("400000");
        assertThat(s.daysLate()).isZero();
        assertThat(s.paidThrough()).isNull();
    }

    @Test
    void aLeaseStartingSoonWithNothingPaidIsDueSoon() {
        RentStanding s = standing(null, LocalDate.of(2025, 12, 22));
        assertThat(s.status()).isEqualTo(Status.DUE_SOON);
        assertThat(s.daysLeft()).isEqualTo(10);
        assertThat(s.nextAmount()).isEqualByComparingTo("2400000");
    }

    @Test
    void anEndedLeasePaidToTheEndIsSettled() {
        RentStanding s = RentStanding.of(JAN_1, LocalDate.of(2026, 3, 31), RENT, 3, tzs(1_200_000), LocalDate.of(2026, 9, 1));
        assertThat(s.status()).isEqualTo(Status.SETTLED);
    }

    @Test
    void anEndedLeaseOnlyOwesUpToItsLastDay() {
        // Paid January only; lease ended 31 March; February and March are owed, nothing after.
        RentStanding s = RentStanding.of(JAN_1, LocalDate.of(2026, 3, 31), RENT, 1, tzs(400_000), LocalDate.of(2026, 9, 1));
        assertThat(s.status()).isEqualTo(Status.OVERDUE);
        assertThat(s.owed()).isEqualByComparingTo("800000");
    }

    @Test
    void theNextPaymentNeverAsksForMoreMonthsThanTheLeaseHasLeft() {
        // 4-month lease paid 3 months ahead with a 6-month cycle: only April is left to pay.
        RentStanding s = RentStanding.of(JAN_1, LocalDate.of(2026, 4, 30), RENT, 6, tzs(1_200_000), LocalDate.of(2026, 3, 20));
        assertThat(s.status()).isEqualTo(Status.DUE_SOON);
        assertThat(s.nextAmount()).isEqualByComparingTo("400000");
    }

    @Test
    void monthEndStartDatesRollCorrectly() {
        LocalDate jan31 = LocalDate.of(2026, 1, 31);
        RentStanding s = RentStanding.of(jan31, null, RENT, 1, tzs(400_000), LocalDate.of(2026, 2, 27));
        assertThat(s.paidUntil()).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(s.status()).isEqualTo(Status.DUE_SOON);
        assertThat(RentStanding.monthsStarted(jan31, LocalDate.of(2026, 3, 1))).isEqualTo(2);
    }
}
