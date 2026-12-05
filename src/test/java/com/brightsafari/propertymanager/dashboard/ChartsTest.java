package com.brightsafari.propertymanager.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

class ChartsTest {

    @Test
    void moneyUsesThousandsSeparators() {
        assertThat(Charts.money("TZS", 3_140_000)).isEqualTo("TZS 3,140,000");
        assertThat(Charts.money("TZS", 0)).isEqualTo("TZS 0");
    }

    @Test
    void compactKeepsUpToTwoDecimalsForMillions() {
        assertThat(Charts.compact(950)).isEqualTo("950");
        assertThat(Charts.compact(12_900)).isEqualTo("12.9K");
        assertThat(Charts.compact(1_460_000)).isEqualTo("1.46M");
        assertThat(Charts.compact(4_200_000)).isEqualTo("4.2M");
        assertThat(Charts.compact(5_000_000)).isEqualTo("5M");
    }

    @Test
    void niceMaxRoundsUpToReadableAxisLimits() {
        assertThat(Charts.niceMax(4_200_000)).isEqualTo(5_000_000);
        assertThat(Charts.niceMax(1_900_000)).isEqualTo(2_000_000);
        assertThat(Charts.niceMax(2_300_000)).isEqualTo(2_500_000);
        assertThat(Charts.niceMax(0)).isEqualTo(1);
    }

    @Test
    void pctHandlesZeroWhole() {
        assertThat(Charts.pct(3, 4)).isEqualTo(75);
        assertThat(Charts.pct(5, 0)).isZero();
    }

    @Test
    void columnChartUsesCleanTicksAndScalesBarsToTheAxis() {
        YearMonth dec = YearMonth.of(2026, 12);
        DashboardView.ColumnChart chart = Charts.columns(List.of(
                new Charts.MonthPoint(dec.minusMonths(1), 2_500_000, 5_000_000),
                new Charts.MonthPoint(dec, 5_000_000, 4_200_000)), "TZS", dec, Locale.ENGLISH);

        assertThat(chart.ticks()).extracting(DashboardView.Tick::label)
                .containsExactly("0", "1M", "2M", "3M", "4M", "5M");
        DashboardView.Column half = chart.columns().get(0);
        DashboardView.Column full = chart.columns().get(1);
        assertThat(full.barH()).isEqualTo(2 * half.barH());
        assertThat(full.current()).isTrue();
        assertThat(half.ratePct()).isEqualTo(50);
        assertThat(full.month()).isEqualTo("Dec");
    }

    @Test
    void sparklineEndsAtTheLastPoint() {
        DashboardView.Sparkline s = Charts.sparkline(1, 2, 3);
        assertThat(s.points().split(" ")).hasSize(3);
        assertThat(s.lastX()).isEqualTo(92.0);
        assertThat(s.lastY()).isEqualTo(4.0); // highest value sits at the top inset
    }
}
