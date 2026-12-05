package com.brightsafari.propertymanager.dashboard;

import static com.brightsafari.propertymanager.dashboard.Charts.money;
import static com.brightsafari.propertymanager.dashboard.Charts.pct;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.brightsafari.propertymanager.dashboard.Charts.MonthPoint;
import com.brightsafari.propertymanager.dashboard.DashboardView.Activity;
import com.brightsafari.propertymanager.dashboard.DashboardView.Hero;
import com.brightsafari.propertymanager.dashboard.DashboardView.OverdueRow;
import com.brightsafari.propertymanager.dashboard.DashboardView.ShareBar;
import com.brightsafari.propertymanager.dashboard.DashboardView.StatTile;

/**
 * Invented, internally consistent sample portfolio used by the design preview at /demo/dashboard.
 * All people, places and figures are fictional. Replaced by real queries on Day 3.
 */
public final class SampleDashboardData {

    private SampleDashboardData() {}

    private static final String CUR = "TZS";

    public static DashboardView build(Locale locale) {
        YearMonth now = YearMonth.of(2026, 12);

        long expected = 4_200_000, collected = 3_140_000;
        // Arrears = sum of the four overdue balances below.
        long rehema = 520_000, baraka = 180_000, juma = 400_000, zawadi = 360_000;
        long arrears = rehema + baraka + juma + zawadi;

        Hero hero = new Hero(money(CUR, collected), money(CUR, expected), pct(collected, expected), "+6 pts", true);

        List<StatTile> tiles = List.of(
                new StatTile("dash.tile.arrears", Charts.compact(arrears), "+12%", true, false, "dash.vs.lastMonth",
                        Charts.sparkline(0.9, 1.1, 1.0, 1.2, 1.1, 1.0, 1.15, 1.3, 1.25, 1.2, 1.3, 1.46), null),
                new StatTile("dash.tile.occupancy", "92%", "+4 pts", true, true, "dash.vs.lastMonth",
                        Charts.sparkline(80, 80, 84, 84, 84, 88, 88, 84, 88, 88, 88, 92), null),
                new StatTile("dash.tile.overdue", "4", "−1", false, true, "dash.vs.lastMonth",
                        Charts.sparkline(6, 5, 5, 6, 4, 5, 5, 4, 6, 5, 5, 4), null),
                new StatTile("dash.tile.daysLate", "6.2", "−1.5", false, true, "dash.vs.lastMonth",
                        Charts.sparkline(9.1, 8.4, 8.8, 7.9, 8.2, 7.5, 7.7, 7.1, 7.4, 7.0, 7.7, 6.2), null));

        DashboardView.ColumnChart chart = Charts.columns(List.of(
                new MonthPoint(now.minusMonths(5), 3_600_000, 3_800_000),
                new MonthPoint(now.minusMonths(4), 3_750_000, 3_800_000),
                new MonthPoint(now.minusMonths(3), 3_700_000, 4_000_000),
                new MonthPoint(now.minusMonths(2), 3_950_000, 4_000_000),
                new MonthPoint(now.minusMonths(1), 3_900_000, 4_200_000),
                new MonthPoint(now, collected, expected)), CUR, now, locale);

        long a0 = rehema + baraka + zawadi, a31 = juma, a61 = 0, a90 = 0;
        long agingMax = Math.max(Math.max(a0, a31), Math.max(a61, a90));
        List<ShareBar> aging = List.of(
                new ShareBar("0–30", money(CUR, a0), pct(a0, agingMax), null, 3),
                new ShareBar("31–60", money(CUR, a31), pct(a31, agingMax), null, 1),
                new ShareBar("61–90", money(CUR, a61), pct(a61, agingMax), null, 0),
                new ShareBar("90+", money(CUR, a90), pct(a90, agingMax), null, 0));

        List<ShareBar> occupancy = List.of(
                new ShareBar("Mbezi Heights", "10 / 10", 100, null, 0),
                new ShareBar("Sinza Court", "7 / 8", 88, null, 0),
                new ShareBar("Kariakoo Plaza", "6 / 7", 86, null, 0));

        long mpesa = 1_880_000, bank = 720_000, tigo = 310_000, cash = 230_000; // sums to collected
        List<ShareBar> methods = List.of(
                new ShareBar("M-Pesa", money(CUR, mpesa), pct(mpesa, collected), pct(mpesa, collected) + "%", 0),
                new ShareBar("Bank", money(CUR, bank), pct(bank, collected), pct(bank, collected) + "%", 0),
                new ShareBar("Tigo Pesa", money(CUR, tigo), pct(tigo, collected), pct(tigo, collected) + "%", 0),
                new ShareBar("Cash", money(CUR, cash), pct(cash, collected), pct(cash, collected) + "%", 0));

        List<OverdueRow> overdue = List.of(
                new OverdueRow("Juma Kileo", "JK", "Sinza Court", "B3", money(CUR, juma), 38, "status.overdue", "danger", 0, null),
                new OverdueRow("Rehema Swai", "RS", "Kariakoo Plaza", "F4", money(CUR, rehema), 12, "status.overdue", "danger", 0, null),
                new OverdueRow("Baraka Mushi", "BM", "Sinza Court", "B1", money(CUR, baraka), 7, "status.partial", "warning", 0, null),
                new OverdueRow("Zawadi Mrema", "ZM", "Mbezi Heights", "A6", money(CUR, zawadi), 2, "status.overdue", "danger", 0, null));

        List<Activity> activity = List.of(
                new Activity("payment", "dash.act.payment", new Object[] {"Neema Joseph", money(CUR, 450_000), "M-Pesa"}, "dash.when.hours", new Object[0]),
                new Activity("reminder", "dash.act.reminder", new Object[] {"Rehema Swai"}, "dash.when.yesterday", new Object[0]),
                new Activity("lease", "dash.act.lease", new Object[] {"Daudi Lema", "Mbezi Heights · A9"}, "dash.when.daysAgo", new Object[] {3}),
                new Activity("payment", "dash.act.payment", new Object[] {"Kariakoo Plaza", money(CUR, 720_000), "Bank"}, "dash.when.daysAgo", new Object[] {4}));

        String period = now.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale));
        return new DashboardView(false, true, period, hero, tiles, chart, aging, money(CUR, arrears),
                occupancy, methods, overdue, activity);
    }
}
