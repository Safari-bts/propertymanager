package com.brightsafari.propertymanager.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.SpaceKind;

class ImportCheckerTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    static ImportRow row(String property, String space, String rent, String tenant, String phone) {
        ImportRow r = new ImportRow();
        r.setProperty(property);
        r.setAddress("Sinza");
        r.setSpace(space);
        r.setRent(rent);
        r.setTenant(tenant);
        r.setPhone(phone);
        if (tenant != null && !tenant.isEmpty()) {
            r.setStartDate("2026-07-01");
        }
        return r;
    }

    static ImportChecker.Review check(List<ImportRow> rows, ImportChecker.Existing existing) {
        ImportChecker.fillDefaults(rows);
        return ImportChecker.check(rows, existing, TODAY);
    }

    static List<String> keys(ImportChecker.RowResult r) {
        return r.issues().stream().map(ImportChecker.Issue::key).toList();
    }

    @Test
    void paidUntilBecomesWholeMonthsOfRent() {
        assertThat(ImportChecker.monthsCovered(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31))).isEqualTo(6);
        assertThat(ImportChecker.monthsCovered(LocalDate.of(2026, 7, 15), LocalDate.of(2026, 10, 14))).isEqualTo(3);
        assertThat(ImportChecker.monthsCovered(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 6, 30))).isZero();

        ImportRow r = row("Block A", "A1", "150000", "Asha Test", "0700000401");
        r.setPaidUntil("2026-12-31");
        ImportChecker.Review review = check(new ArrayList<>(List.of(r)), ImportChecker.Existing.none());
        ImportChecker.Parsed p = review.rows().get(0).parsed();
        assertThat(p.totalPaid()).isEqualByComparingTo("900000");
        assertThat(p.paidOn()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(review.ready()).isTrue();
    }

    @Test
    void fillsTheGapsVisiblyAndFlagsAssumedMonthly() {
        List<ImportRow> rows = new ArrayList<>(List.of(
                row("Kariakoo Plaza", "F1", "400000", "Asha Test", "0700000402"),
                row("Nyumba ya Tegeta", "", "900000", "", "")));
        rows.get(0).setSpaceType("FRAME");
        rows.get(0).setAmountPaid("800000");
        ImportChecker.Review review = check(rows, ImportChecker.Existing.none());

        assertThat(rows.get(0).getPropertyType()).isEqualTo("COMMERCIAL");
        assertThat(rows.get(0).getLanguage()).isEqualTo("sw");
        assertThat(rows.get(0).getCycle()).isEqualTo("1");
        assertThat(rows.get(0).getMethod()).isEqualTo("CASH");
        assertThat(keys(review.rows().get(0))).contains("import.n.cycleAssumed");
        assertThat(rows.get(1).getPropertyType()).isEqualTo("HOUSE");
        assertThat(review.rows().get(1).parsed().kind()).isEqualTo(SpaceKind.WHOLE);
        assertThat(review.newProperties()).isEqualTo(2);
        assertThat(review.ready()).isTrue();
    }

    @Test
    void catchesTheMistakesThatWouldBreakTheData() {
        List<ImportRow> rows = new ArrayList<>(List.of(
                row("Block A", "A1", "150000", "Asha Test", "0700000403"),
                row("Block A", "a1", "150000", "", ""),                       // same room twice
                row("Block A", "A2", "", "Peter Test", "0700000403"),          // same phone, other name; no rent
                row("Block A", "A3", "abc", "", ""),                           // unreadable rent
                row("", "A4", "150000", "", ""),                               // no property
                row("Block A", "A5", "150000", "Mary Test", "12")));           // bad phone
        ImportChecker.Review review = check(rows, ImportChecker.Existing.none());

        assertThat(keys(review.rows().get(0))).doesNotContain("import.e.duplicateSpace");
        assertThat(keys(review.rows().get(1))).contains("import.e.duplicateSpace");
        assertThat(keys(review.rows().get(2))).contains("import.e.phoneShared", "import.e.rentNeeded");
        assertThat(keys(review.rows().get(3))).contains("import.e.amount");
        assertThat(keys(review.rows().get(4))).contains("import.e.property");
        assertThat(keys(review.rows().get(5))).contains("import.e.phoneBad");
        assertThat(review.problemRows()).isEqualTo(5);
        assertThat(review.ready()).isFalse();

        // Unticking the broken rows makes the rest importable.
        for (int i = 1; i < rows.size(); i++) {
            rows.get(i).setInclude(false);
        }
        assertThat(ImportChecker.check(rows, ImportChecker.Existing.none(), TODAY).ready()).isTrue();
    }

    @Test
    void respectsWhatTheLandlordAlreadyHas() {
        ImportChecker.Existing existing = new ImportChecker.Existing(
                Map.of("block a", PropertyType.APARTMENT),
                Map.of("block a|a1", new ImportChecker.ExistingSpace(SpaceKind.ROOM, true, new BigDecimal("150000")),
                       "block a|a2", new ImportChecker.ExistingSpace(SpaceKind.ROOM, false, new BigDecimal("150000"))),
                Map.of("0700000404", "Asha Test", "0700000405", "Someone Else"));
        List<ImportRow> rows = new ArrayList<>(List.of(
                row("Block A", "A1", "", "Juma Test", "0700000406"),   // occupied
                row("block a", "A2", "", "Asha Test", "0700000404"),   // free room, known tenant, rent from the room
                row("Block A", "A3", "150000", "Neema Test", "0700000405"))); // phone belongs to someone else
        ImportChecker.Review review = check(rows, existing);

        assertThat(keys(review.rows().get(0))).contains("import.e.occupied", "import.n.existingProperty");
        assertThat(keys(review.rows().get(1))).contains("import.n.existingSpace", "import.n.existingTenant")
                .doesNotContain("import.e.rentNeeded");
        assertThat(review.rows().get(1).blocked()).isFalse();
        assertThat(keys(review.rows().get(2))).contains("import.e.phoneTaken");
        assertThat(review.newProperties()).isZero();
        assertThat(review.newTenants()).isEqualTo(1);
    }

    @Test
    void oneBuildingHasOneType() {
        List<ImportRow> rows = new ArrayList<>(List.of(
                row("Block A", "A1", "150000", "", ""),
                row("Block A", "F1", "150000", "", "")));
        rows.get(0).setPropertyType("APARTMENT");
        rows.get(1).setPropertyType("COMMERCIAL");
        ImportChecker.Review review = check(rows, ImportChecker.Existing.none());
        assertThat(keys(review.rows().get(1))).contains("import.e.typeConflict");
    }

    @Test
    void landIsImportedAsPlots() {
        List<ImportRow> rows = new ArrayList<>(List.of(
                row("Shamba la Kibaha", "Plot 1", "200000", "Juma Test", "0700000411"),
                row("Shamba la Kibaha", "Plot 2", "180000", "", "")));
        rows.get(0).setPropertyType("Kiwanja / shamba");
        ImportChecker.Review review = check(rows, ImportChecker.Existing.none());
        assertThat(review.ready()).isTrue();
        for (ImportChecker.RowResult r : review.rows()) {
            assertThat(r.parsed().type()).isEqualTo(PropertyType.LAND);
            assertThat(r.parsed().kind()).isEqualTo(SpaceKind.PLOT);
            assertThat(r.parsed().roomType()).isNull();
        }
    }
}
