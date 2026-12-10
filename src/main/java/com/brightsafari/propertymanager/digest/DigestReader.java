package com.brightsafari.propertymanager.digest;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.bills.BillService;
import com.brightsafari.propertymanager.bills.BillService.BillRow;
import com.brightsafari.propertymanager.config.LocaleConfig;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.LeaseService.LeaseRow;
import com.brightsafari.propertymanager.service.RentStanding;
import com.brightsafari.propertymanager.web.Fmt;

/** What the signed-in landlord should know this morning. Everything it reads is limited to that landlord. */
@Component
class DigestReader {

    static final int RENT_DUE_DAYS = 7;
    static final int BILL_DUE_DAYS = 14;
    static final int LEASE_END_DAYS = 30;

    private final LeaseService leases;
    private final BillService bills;
    private final Fmt fmt;

    DigestReader(LeaseService leases, BillService bills, Fmt fmt) {
        this.leases = leases;
        this.bills = bills;
        this.fmt = fmt;
    }

    @Transactional(readOnly = true)
    public List<DigestItem> read(boolean sw) {
        LocalDate today = leases.today();
        List<DigestItem> items = new ArrayList<>();
        for (LeaseRow r : leases.active()) {
            rent(r, sw, items);
            leaseEnd(r.lease(), today, sw, items);
        }
        for (BillRow r : bills.list()) {
            bill(r, sw, items);
        }
        items.sort(Comparator.comparing(DigestItem::section));
        return items;
    }

    private void rent(LeaseRow r, boolean sw, List<DigestItem> items) {
        RentStanding s = r.standing();
        String id = r.lease().getId() + ":" + s.paidUntil();
        if (s.status() == RentStanding.Status.OVERDUE && s.owed().signum() > 0) {
            long d = s.daysLate();
            items.add(new DigestItem("rent-late:" + id + ":" + d / 7, DigestItem.Section.OVERDUE,
                    who(r.lease()) + ": " + fmt.money(s.owed()) + " (" + late(d, sw) + ")"));
        } else if (s.status() == RentStanding.Status.DUE_SOON && s.daysLeft() <= RENT_DUE_DAYS
                && s.nextAmount().signum() > 0) {
            items.add(new DigestItem("rent-due:" + id, DigestItem.Section.RENT_DUE,
                    who(r.lease()) + ": " + fmt.money(s.nextAmount()) + ", " + due(s.paidUntil(), s.daysLeft(), sw)));
        }
    }

    private void leaseEnd(Lease l, LocalDate today, boolean sw, List<DigestItem> items) {
        LocalDate end = l.getEndDate();
        if (end == null || ChronoUnit.DAYS.between(today, end) > LEASE_END_DAYS) {
            return;
        }
        if (end.isBefore(today)) {
            items.add(new DigestItem("lease-ended:" + l.getId() + ":" + end, DigestItem.Section.LEASES, who(l)
                    + (sw ? ": mkataba uliisha " + date(end, true) + ". Funga mkataba, au andika mpya kama anaendelea."
                          : ": the lease ended on " + date(end, false) + ". End it, or write a new one if they are staying.")));
        } else {
            items.add(new DigestItem("lease-end:" + l.getId() + ":" + end, DigestItem.Section.LEASES, who(l)
                    + (sw ? ": mkataba unaisha " : ": the lease ends on ") + date(end, sw)));
        }
    }

    private void bill(BillRow r, boolean sw, List<DigestItem> items) {
        if (r.isFinished() || r.daysLeft() > BILL_DUE_DAYS) {
            return;
        }
        String id = r.bill().getId() + ":" + r.bill().getNextDueOn();
        String what = r.bill().getTitle() + ": " + fmt.money(r.bill().getAmount());
        if (r.isOverdue()) {
            items.add(new DigestItem("bill-late:" + id + ":" + r.getDaysLate() / 7, DigestItem.Section.BILLS,
                    what + " (" + late(r.getDaysLate(), sw) + ")"));
        } else {
            items.add(new DigestItem("bill-due:" + id, DigestItem.Section.BILLS,
                    what + ", " + due(r.bill().getNextDueOn(), r.daysLeft(), sw)));
        }
    }

    private static String who(Lease l) {
        return l.getTenant().getFullName() + ", " + l.getUnit().getDisplayName();
    }

    private static String late(long days, boolean sw) {
        if (days == 0) {
            return sw ? "inatakiwa leo" : "due today";
        }
        return sw ? "imechelewa siku " + days : days == 1 ? "1 day late" : days + " days late";
    }

    private static String due(LocalDate on, long days, boolean sw) {
        String when = days == 0 ? (sw ? "leo" : "today")
                : days == 1 ? (sw ? "kesho" : "tomorrow")
                : sw ? "siku " + days + " zijazo" : "in " + days + " days";
        return (sw ? "mwisho " : "due ") + date(on, sw) + " (" + when + ")";
    }

    private static String date(LocalDate d, boolean sw) {
        return d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(sw ? LocaleConfig.SWAHILI : Locale.UK));
    }
}
