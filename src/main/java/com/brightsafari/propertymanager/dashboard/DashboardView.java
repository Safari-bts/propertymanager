package com.brightsafari.propertymanager.dashboard;

import java.util.List;

/**
 * Everything the dashboard template needs, already formatted and with chart geometry pre-computed,
 * so the template stays logic-free. Built from sample data today and from the database on Day 3.
 */
public record DashboardView(
        /** True on the signed-in dashboard (real data), false on the public design preview. */
        boolean live,
        /** False while a live account has no leases yet (charts would be empty). */
        boolean hasLeases,
        String periodLabel,
        Hero hero,
        List<StatTile> tiles,
        ColumnChart collections,
        List<ShareBar> aging,
        String agingTotal,
        List<ShareBar> occupancy,
        List<ShareBar> methods,
        List<OverdueRow> overdue,
        List<Activity> activity) {

    /**
     * The one headline number: rent collected this month, with progress toward what fell due.
     * {@code rateDelta} is null when there is no comparison to show.
     */
    public record Hero(String collected, String expected, int ratePct, String rateDelta, boolean rateDeltaGood) {}

    /**
     * A KPI tile. {@code delta} is already signed text ("+4 pts"); {@code good} says whether the
     * direction is favourable (drives colour, alongside an arrow so it is never colour-only).
     */
    public record StatTile(String labelKey, String value, String delta, boolean up, boolean good,
                           String deltaContextKey, Sparkline spark, Object[] contextArgs) {

        /** A tile without trend: a value and a context line such as "3 tenants". */
        public static StatTile plain(String labelKey, String value, String contextKey, Object... args) {
            return new StatTile(labelKey, value, null, false, true, contextKey, null, args);
        }
    }

    public record Sparkline(String points, double lastX, double lastY) {}

    /** Monthly columns (collected) with an expected-rent marker per month. */
    public record ColumnChart(int width, int height, int baselineY, List<Column> columns, List<Tick> ticks) {}

    public record Column(String month, String collected, String expected, int ratePct, boolean current,
                         double x, double barX, double barY, double barH, double markerY,
                         double slotX, double slotW) {}

    public record Tick(double y, String label) {}

    /** One horizontal bar: label, formatted value and fill percentage (0–100). */
    public record ShareBar(String label, String value, int pct, String detail, int count) {}

    /**
     * A tenant who needs attention. {@code unit} is null for a whole house. {@code dueIn} is used for
     * "due soon" rows; {@code leaseId} is null in the preview.
     */
    public record OverdueRow(String tenant, String initials, String property, String unit, String owed,
                             int daysLate, String statusKey, String badge, int dueIn, Long leaseId) {}

    public record Activity(String kind, String textKey, Object[] args, String whenKey, Object[] whenArgs) {}
}
