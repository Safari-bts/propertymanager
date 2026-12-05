package com.brightsafari.propertymanager.dashboard;

import static com.brightsafari.propertymanager.dashboard.Charts.money;
import static com.brightsafari.propertymanager.dashboard.Charts.pct;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.dashboard.Charts.MonthPoint;
import com.brightsafari.propertymanager.dashboard.DashboardView.Activity;
import com.brightsafari.propertymanager.dashboard.DashboardView.Hero;
import com.brightsafari.propertymanager.dashboard.DashboardView.OverdueRow;
import com.brightsafari.propertymanager.dashboard.DashboardView.ShareBar;
import com.brightsafari.propertymanager.dashboard.DashboardView.StatTile;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.Payment;
import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.LeaseService.LeaseRow;
import com.brightsafari.propertymanager.service.MaintenanceService;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.RentStanding;

/**
 * The signed-in dashboard, built from the landlord's own leases, payments and maintenance requests.
 *
 * <p>Because Tanzanian tenants usually pay several months in advance, "expected this month" is not
 * the sum of monthly rents. It is what actually fell due this month: the money received this month
 * plus whatever will still be owed at the end of the month.
 */
@Service
@Transactional(readOnly = true)
public class LiveDashboard {

    private static final String CUR = "TZS";
    private static final int ATTENTION_ROWS = 8;
    private static final int ACTIVITY_ROWS = 6;

    private final LeaseService leases;
    private final PropertyService properties;
    private final MaintenanceService maintenance;

    public LiveDashboard(LeaseService leases, PropertyService properties, MaintenanceService maintenance) {
        this.leases = leases;
        this.properties = properties;
        this.maintenance = maintenance;
    }

    public DashboardView build(Locale locale) {
        LocalDate today = leases.today();
        YearMonth month = YearMonth.from(today);
        LocalDate monthEnd = month.atEndOfMonth();

        List<LeaseRow> all = leases.list();
        List<LeaseRow> active = all.stream().filter(r -> r.lease().isActive()).toList();
        List<Payment> payments = leases.allPayments();

        // ----- Hero: collected this month vs what fell due this month -----
        long collected = sum(payments.stream().filter(p -> YearMonth.from(p.getPaidOn()).equals(month)).map(Payment::getAmount).toList());
        long stillDue = sum(active.stream().map(r -> standingOn(r.lease(), r, monthEnd).owed()).toList());
        long expected = collected + stillDue;
        Hero hero = new Hero(money(CUR, collected), money(CUR, expected),
                expected == 0 ? (collected > 0 ? 100 : 0) : pct(collected, expected), null, true);

        // ----- Tiles -----
        List<LeaseRow> overdue = active.stream().filter(r -> r.standing().status() == RentStanding.Status.OVERDUE).toList();
        List<LeaseRow> dueSoon = active.stream().filter(r -> r.standing().status() == RentStanding.Status.DUE_SOON).toList();
        long arrears = sum(overdue.stream().map(r -> r.standing().owed()).toList());
        long dueSoonTotal = sum(dueSoon.stream().map(r -> r.standing().nextAmount()).toList());

        List<Unit> spaces = properties.allSpaces();
        Set<Long> let = active.stream().filter(r -> !r.lease().getStartDate().isAfter(today))
                .map(r -> r.lease().getUnit().getId()).collect(Collectors.toSet());
        long[] maint = maintenance.openAndUrgent();

        List<StatTile> tiles = List.of(
                StatTile.plain("dash.tile.arrears", Charts.compact(arrears), "dash.tile.arrears.sub", overdue.size()),
                StatTile.plain("dash.tile.occupancy", pct(let.size(), spaces.size()) + "%", "dash.tile.occupancy.sub", let.size(), spaces.size()),
                StatTile.plain("dash.tile.dueSoon", Charts.compact(dueSoonTotal), "dash.tile.dueSoon.sub", dueSoon.size()),
                StatTile.plain("dash.tile.maint", Long.toString(maint[0]), "dash.tile.maint.sub", maint[1]));

        // ----- Chart: money received per month vs the monthly rent of all leases -----
        List<MonthPoint> points = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth m = month.minusMonths(i);
            long got = sum(payments.stream().filter(p -> YearMonth.from(p.getPaidOn()).equals(m)).map(Payment::getAmount).toList());
            long roll = sum(all.stream().map(LeaseRow::lease).filter(l -> runsIn(l, m)).map(Lease::getMonthlyRent).toList());
            points.add(new MonthPoint(m, got, roll));
        }
        DashboardView.ColumnChart chart = Charts.columns(points, CUR, month, locale);

        // ----- Arrears by age -----
        long[] buckets = new long[4];
        int[] counts = new int[4];
        for (LeaseRow r : overdue) {
            long d = r.standing().daysLate();
            int b = d <= 30 ? 0 : d <= 60 ? 1 : d <= 90 ? 2 : 3;
            buckets[b] += r.standing().owed().longValue();
            counts[b]++;
        }
        long agingMax = Math.max(Math.max(buckets[0], buckets[1]), Math.max(buckets[2], buckets[3]));
        String[] labels = {"0–30", "31–60", "61–90", "90+"};
        List<ShareBar> aging = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            aging.add(new ShareBar(labels[i], money(CUR, buckets[i]), pct(buckets[i], agingMax), null, counts[i]));
        }

        // ----- Needs attention: overdue (most late first), then due soon (soonest first) -----
        List<OverdueRow> attention = new ArrayList<>();
        overdue.stream().sorted(Comparator.comparingLong((LeaseRow r) -> -r.standing().daysLate()))
                .forEach(r -> attention.add(row(r, r.standing().owed(), "status.overdue", "danger")));
        dueSoon.stream().sorted(Comparator.comparingLong((LeaseRow r) -> r.standing().daysLeft()))
                .forEach(r -> attention.add(row(r, r.standing().nextAmount(), "status.dueSoon", "warning")));

        // ----- Occupancy by property -----
        Map<String, int[]> byProperty = new LinkedHashMap<>();
        for (Unit u : spaces) {
            int[] c = byProperty.computeIfAbsent(u.getProperty().getName(), k -> new int[2]);
            c[1]++;
            if (let.contains(u.getId())) c[0]++;
        }
        List<ShareBar> occupancy = byProperty.entrySet().stream()
                .map(e -> new ShareBar(e.getKey(), e.getValue()[0] + " / " + e.getValue()[1],
                        pct(e.getValue()[0], e.getValue()[1]), null, 0))
                .toList();

        // ----- How tenants pay (last 90 days) -----
        LocalDate since = today.minusDays(90);
        Map<PaymentMethod, Long> byMethod = new EnumMap<>(PaymentMethod.class);
        payments.stream().filter(p -> !p.getPaidOn().isBefore(since))
                .forEach(p -> byMethod.merge(p.getMethod(), p.getAmount().longValue(), Long::sum));
        long methodTotal = byMethod.values().stream().mapToLong(Long::longValue).sum();
        List<ShareBar> methods = byMethod.entrySet().stream()
                .sorted(Map.Entry.<PaymentMethod, Long>comparingByValue().reversed())
                .map(e -> new ShareBar("pay.method." + e.getKey(), money(CUR, e.getValue()),
                        pct(e.getValue(), methodTotal), pct(e.getValue(), methodTotal) + "%", 0))
                .toList();

        // ----- Recent activity -----
        record Event(LocalDate date, long order, Activity activity) {}
        List<Event> events = new ArrayList<>();
        for (Payment p : payments) {
            events.add(new Event(p.getPaidOn(), p.getId(), new Activity("payment", "dash.act.payment",
                    new Object[] {p.getLease().getTenant().getFullName(), money(CUR, p.getAmount().longValue()), p.getMethod().label()},
                    null, null)));
        }
        for (LeaseRow r : all) {
            Lease l = r.lease();
            events.add(new Event(l.getStartDate(), l.getId(), new Activity("lease", "dash.act.lease",
                    new Object[] {l.getTenant().getFullName(), l.getUnit().getDisplayName()}, null, null)));
        }
        for (MaintenanceRequest m : maintenance.list(null)) {
            events.add(new Event(m.getReportedOn(), m.getId(), new Activity("maint", "dash.act.maint",
                    new Object[] {m.getTitle(), m.getUnit().getDisplayName()}, null, null)));
        }
        List<Activity> activity = events.stream()
                .filter(e -> !e.date().isAfter(today))
                .sorted(Comparator.comparing(Event::date).reversed().thenComparing(Event::order, Comparator.reverseOrder()))
                .limit(ACTIVITY_ROWS)
                .map(e -> withWhen(e.activity(), ChronoUnit.DAYS.between(e.date(), today)))
                .toList();

        String period = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale));
        return new DashboardView(true, !all.isEmpty(), period, hero, tiles, chart, aging, money(CUR, arrears),
                occupancy, methods, attention.stream().limit(ATTENTION_ROWS).toList(), activity);
    }

    /** Standing as of another day (e.g. the end of this month), from the payments already counted. */
    private static RentStanding standingOn(Lease l, LeaseRow r, LocalDate day) {
        BigDecimal paid = l.getMonthlyRent().multiply(BigDecimal.valueOf(r.standing().monthsCovered())).add(r.standing().credit());
        return RentStanding.of(l.getStartDate(), l.getEndDate(), l.getMonthlyRent(), l.getCycleMonths(), paid, day);
    }

    /** Did the lease run for at least part of month m? */
    private static boolean runsIn(Lease l, YearMonth m) {
        return !l.getStartDate().isAfter(m.atEndOfMonth())
                && (l.getEndDate() == null || !l.getEndDate().isBefore(m.atDay(1)));
    }

    private static OverdueRow row(LeaseRow r, BigDecimal amount, String statusKey, String badge) {
        Lease l = r.lease();
        Unit u = l.getUnit();
        return new OverdueRow(l.getTenant().getFullName(), l.getTenant().getInitials(), u.getProperty().getName(),
                u.isWhole() ? null : u.getLabel(), money(CUR, amount.longValue()),
                (int) r.standing().daysLate(), statusKey, badge, (int) r.standing().daysLeft(), l.getId());
    }

    private static Activity withWhen(Activity a, long daysAgo) {
        String key = daysAgo == 0 ? "dash.when.today" : daysAgo == 1 ? "dash.when.yesterday" : "dash.when.daysAgo";
        return new Activity(a.kind(), a.textKey(), a.args(), key, new Object[] {daysAgo});
    }

    private static long sum(List<BigDecimal> values) {
        return values.stream().filter(v -> v != null).mapToLong(BigDecimal::longValue).sum();
    }
}
