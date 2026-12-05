package com.brightsafari.propertymanager.dashboard;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Number formatting and SVG geometry helpers for the dashboard. Pure functions, easy to unit-test. */
public final class Charts {

    private Charts() {}

    private static final DecimalFormat GROUPED = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ENGLISH));

    /** "TZS 3,140,000" */
    public static String money(String currency, long amount) {
        return currency + " " + GROUPED.format(amount);
    }

    /** Compact form for axes and tiles: 950 → "950", 12_900 → "12.9K", 4_200_000 → "4.2M". */
    public static String compact(long value) {
        long abs = Math.abs(value);
        if (abs >= 1_000_000) return trim2(value / 1_000_000.0) + "M";
        if (abs >= 1_000) return trim(value / 1_000.0) + "K";
        return Long.toString(value);
    }

    /** Two decimals, trailing zeros dropped: 1.46 → "1.46", 4.20 → "4.2", 5.00 → "5". */
    private static String trim2(double d) {
        String s = String.format(Locale.ROOT, "%.2f", d).replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    private static String trim(double d) {
        String s = String.format(Locale.ROOT, "%.1f", d);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** Smallest "nice" axis maximum (1, 2, 2.5, 5 × 10^n) that is ≥ value. */
    public static long niceMax(long value) {
        if (value <= 0) return 1;
        double magnitude = Math.pow(10, Math.floor(Math.log10(value)));
        for (double step : new double[] {1, 2, 2.5, 5, 10}) {
            if (step * magnitude >= value) return (long) (step * magnitude);
        }
        return (long) (10 * magnitude);
    }

    static final long MIN_AXIS = 100_000;

    public record MonthPoint(YearMonth month, long collected, long expected) {}

    /** Lays out a column chart: one collected bar per month plus an expected-rent marker. */
    public static DashboardView.ColumnChart columns(List<MonthPoint> points, String currency,
                                                    YearMonth current, Locale locale) {
        int width = 640, height = 240, padLeft = 48, padRight = 8, padTop = 12, padBottom = 28;
        int plotH = height - padTop - padBottom;
        int baseline = padTop + plotH;
        double barW = 24;

        // Floor of 100,000 so an empty chart still has a readable axis (0, 25K, 50K, 75K, 100K).
        long max = niceMax(Math.max(MIN_AXIS, points.stream().mapToLong(p -> Math.max(p.collected(), p.expected())).max().orElse(0)));
        double slotW = (width - padLeft - padRight) / (double) points.size();

        List<DashboardView.Column> cols = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            MonthPoint p = points.get(i);
            double slotX = padLeft + i * slotW;
            double cx = slotX + slotW / 2;
            double barH = plotH * (p.collected() / (double) max);
            double markerY = baseline - plotH * (p.expected() / (double) max);
            int rate = p.expected() == 0 ? 0 : (int) Math.round(100.0 * p.collected() / p.expected());
            cols.add(new DashboardView.Column(
                    p.month().getMonth().getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                    money(currency, p.collected()), money(currency, p.expected()), rate,
                    p.month().equals(current),
                    round(cx), round(cx - barW / 2), round(baseline - barH), round(barH), round(markerY),
                    round(slotX), round(slotW)));
        }

        List<DashboardView.Tick> ticks = new ArrayList<>();
        // 5 ticks when the axis max starts with 5 or 2.5 (clean 1M / 0.5M steps), otherwise 4.
        double lead = max / Math.pow(10, Math.floor(Math.log10(max)));
        int tickCount = (lead == 5 || lead == 2.5) ? 5 : 4;
        for (int t = 0; t <= tickCount; t++) {
            long v = max * t / tickCount;
            ticks.add(new DashboardView.Tick(round(baseline - plotH * (v / (double) max)), compact(v)));
        }
        return new DashboardView.ColumnChart(width, height, baseline, cols, ticks);
    }

    /** 12-point sparkline in a 96×28 box (2px inset so the end-dot is not clipped). */
    public static DashboardView.Sparkline sparkline(double... values) {
        double w = 96, h = 28, inset = 4;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double v : values) { min = Math.min(min, v); max = Math.max(max, v); }
        double range = max - min == 0 ? 1 : max - min;
        StringBuilder sb = new StringBuilder();
        double x = 0, y = 0;
        for (int i = 0; i < values.length; i++) {
            x = inset + (w - 2 * inset) * i / (values.length - 1);
            y = inset + (h - 2 * inset) * (1 - (values[i] - min) / range);
            sb.append(round(x)).append(',').append(round(y)).append(' ');
        }
        return new DashboardView.Sparkline(sb.toString().trim(), round(x), round(y));
    }

    public static int pct(long part, long whole) {
        return whole == 0 ? 0 : (int) Math.round(100.0 * part / whole);
    }

    private static double round(double d) {
        return Math.round(d * 10) / 10.0;
    }
}
