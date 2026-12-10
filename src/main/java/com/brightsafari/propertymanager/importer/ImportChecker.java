package com.brightsafari.propertymanager.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.RoomType;
import com.brightsafari.propertymanager.domain.SpaceKind;

/**
 * Reads and checks import rows against each other and against what the landlord already has.
 * Produces, per row, the typed values to save and the problems to show. Pure logic: the existing data is
 * passed in, so it is easy to test and the same checks run on the review screen and again just before saving.
 */
public final class ImportChecker {

    /** What the landlord already has, keyed the way rows are matched. */
    public record Existing(
            /** name key → type */
            Map<String, PropertyType> properties,
            /** name key + "|" + label key → space info */
            Map<String, ExistingSpace> spaces,
            /** phone key → tenant name */
            Map<String, String> tenantsByPhone) {

        public static Existing none() {
            return new Existing(Map.of(), Map.of(), Map.of());
        }
    }

    public record ExistingSpace(SpaceKind kind, boolean occupied, BigDecimal defaultRent) {}

    /** A problem (blocks the row) or a note (just information). Field = the column to highlight, may be null. */
    public record Issue(String key, String field, boolean blocking, Object... args) {}

    /** A row read into the app's types. Null fields mean "not given". */
    public record Parsed(
            String propertyName, String propertyKey, PropertyType type, String address, String city,
            String label, SpaceKind kind, RoomType roomType, BigDecimal rent,
            String tenantName, String phone, String phoneKey, String email, String language,
            LocalDate start, Integer cycle, BigDecimal totalPaid, LocalDate paidOn, PaymentMethod method,
            String reference) {

        public boolean hasTenant() {
            return tenantName != null || phone != null;
        }

        public String spaceKey() {
            return propertyKey + "|" + (label == null ? "" : label.toLowerCase(java.util.Locale.ROOT));
        }
    }

    public record RowResult(int index, ImportRow row, Parsed parsed, List<Issue> issues) {

        public boolean included() {
            return row.isInclude();
        }

        public boolean blocked() {
            return issues.stream().anyMatch(Issue::blocking);
        }

        public boolean hasIssue(String field) {
            return issues.stream().anyMatch(i -> i.blocking() && field.equals(i.field()));
        }

        public List<Issue> problems() {
            return issues.stream().filter(Issue::blocking).toList();
        }

        public List<Issue> notes() {
            return issues.stream().filter(i -> !i.blocking()).toList();
        }
    }

    /** The whole check: every row, plus what importing would create. */
    public record Review(List<RowResult> rows, int newProperties, int newSpaces, int newTenants, int newLeases,
                         int problemRows, int includedRows) {

        public boolean ready() {
            return problemRows == 0 && includedRows > 0;
        }
    }

    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ]{9,16}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private ImportChecker() {}

    // ------------------------------------------------------------------ defaults shown on the review screen

    /**
     * Fills the gaps a landlord's file usually has, visibly (the review screen shows the values): the
     * property type when it can be told from the other rows, the room type, the tenant's language, how
     * often they pay (assumed monthly, flagged) and the payment method.
     */
    public static void fillDefaults(List<ImportRow> rows) {
        Map<String, PropertyType> typeOf = new HashMap<>();
        for (ImportRow r : rows) {
            PropertyType t = Values.propertyType(r.getPropertyType());
            if (t != null) {
                typeOf.putIfAbsent(Values.nameKey(r.getProperty()), t);
            }
        }
        // Infer a missing type from the spaces: frames → commercial, plots → land, rooms → apartment, no label → house.
        Map<String, Set<SpaceKind>> kinds = new HashMap<>();
        Map<String, Boolean> anyLabel = new HashMap<>();
        for (ImportRow r : rows) {
            String k = Values.nameKey(r.getProperty());
            SpaceKind kind = Values.blank(r.getSpace()) ? null
                    : "FRAME".equals(r.getSpaceType()) ? SpaceKind.FRAME
                    : "PLOT".equals(r.getSpaceType()) ? SpaceKind.PLOT : SpaceKind.ROOM;
            if (kind != null) {
                kinds.computeIfAbsent(k, x -> new HashSet<>()).add(kind);
                anyLabel.put(k, true);
            }
        }
        for (ImportRow r : rows) {
            String k = Values.nameKey(r.getProperty());
            if (Values.blank(r.getProperty())) {
                continue;
            }
            PropertyType t = typeOf.get(k);
            if (t == null) {
                Set<SpaceKind> ks = kinds.getOrDefault(k, Set.of());
                t = !anyLabel.getOrDefault(k, false) ? PropertyType.HOUSE
                        : ks.size() > 1 ? PropertyType.MIXED
                        : ks.contains(SpaceKind.FRAME) ? PropertyType.COMMERCIAL
                        : ks.contains(SpaceKind.PLOT) ? PropertyType.LAND : PropertyType.APARTMENT;
                typeOf.put(k, t);
            }
            if (Values.blank(r.getPropertyType())) {
                r.setPropertyType(t.name());
            }
            if (Values.blank(r.getSpaceType())) {
                if (t == PropertyType.COMMERCIAL) {
                    r.setSpaceType("FRAME");
                } else if (t == PropertyType.LAND) {
                    r.setSpaceType("PLOT");
                } else if (t == PropertyType.APARTMENT) {
                    r.setSpaceType(RoomType.SINGLE.name());
                }
            }
            if (r.hasTenant()) {
                if (Values.blank(r.getLanguage())) {
                    r.setLanguage("sw");
                }
                if (Values.blank(r.getCycle())) {
                    r.setCycle("1");
                    r.setCycleAssumed(true);
                }
                boolean paid = !Values.blank(r.getAmountPaid()) || !Values.blank(r.getPaidUntil());
                if (paid && Values.blank(r.getMethod())) {
                    r.setMethod(PaymentMethod.CASH.name());
                }
            }
        }
    }

    // ------------------------------------------------------------------ the check

    public static Review check(List<ImportRow> rows, Existing existing, LocalDate today) {
        List<RowResult> results = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            ImportRow row = rows.get(i);
            List<Issue> issues = new ArrayList<>();
            Parsed p = row.isInclude() ? parse(row, issues, today) : null;
            results.add(new RowResult(i, row, p, issues));
        }

        // ----- across rows (included, readable ones only) -----
        Map<String, PropertyType> typeInFile = new HashMap<>();
        Map<String, Integer> firstRowOfProperty = new LinkedHashMap<>();
        Map<String, String> addressOf = new HashMap<>();
        Set<String> spacesSeen = new HashSet<>();
        Map<String, String> nameOfPhone = new HashMap<>();
        int newProperties = 0, newSpaces = 0, newLeases = 0;
        Set<String> newTenantPhones = new HashSet<>();

        for (RowResult r : results) {
            Parsed p = r.parsed();
            if (p == null || p.propertyKey() == null) {
                continue;
            }
            if (p.address() != null) {
                addressOf.putIfAbsent(p.propertyKey(), p.address());
            }
        }

        for (RowResult r : results) {
            Parsed p = r.parsed();
            if (p == null || p.propertyKey() == null || p.type() == null) {
                continue;
            }
            List<Issue> issues = r.issues();
            String pk = p.propertyKey();

            // One type per building, and it must match a building the landlord already has.
            PropertyType first = typeInFile.putIfAbsent(pk, p.type());
            if (first != null && first != p.type()) {
                issues.add(new Issue("import.e.typeConflict", "propertyType", true, p.propertyName()));
            }
            PropertyType had = existing.properties().get(pk);
            if (had != null && had != p.type() && !(p.kind() != null && had.kinds().contains(p.kind()))) {
                issues.add(new Issue("import.e.existingType", "propertyType", true, p.propertyName()));
            }
            boolean firstRow = firstRowOfProperty.putIfAbsent(pk, r.index()) == null;
            if (had == null && firstRow) {
                newProperties++;
                if (addressOf.get(pk) == null) {
                    issues.add(new Issue("import.e.address", "address", true));
                }
            } else if (had != null && firstRow) {
                issues.add(new Issue("import.n.existingProperty", "property", false, p.propertyName()));
            }

            // Each space once.
            if (p.kind() != null && (p.kind() == SpaceKind.WHOLE || p.label() != null)) {
                if (!spacesSeen.add(p.spaceKey())) {
                    issues.add(new Issue(p.kind() == SpaceKind.WHOLE ? "import.e.duplicateHouse" : "import.e.duplicateSpace",
                            "space", true, p.label()));
                    continue;
                }
                ExistingSpace es = existing.spaces().get(p.spaceKey());
                if (es != null) {
                    if (p.hasTenant() && es.occupied()) {
                        issues.add(new Issue("import.e.occupied", "space", true));
                    } else {
                        issues.add(new Issue("import.n.existingSpace", "space", false));
                    }
                    if (p.hasTenant() && p.rent() == null && es.defaultRent() == null) {
                        issues.add(new Issue("import.e.rentNeeded", "rent", true));
                    }
                } else {
                    newSpaces++;
                    if (p.hasTenant() && p.rent() == null) {
                        issues.add(new Issue("import.e.rentNeeded", "rent", true));
                    }
                }
            }

            // A phone number is one person.
            if (p.hasTenant() && p.phoneKey() != null && p.tenantName() != null) {
                String inFile = nameOfPhone.putIfAbsent(p.phoneKey(), p.tenantName());
                if (inFile != null && !Values.nameKey(inFile).equals(Values.nameKey(p.tenantName()))) {
                    issues.add(new Issue("import.e.phoneShared", "phone", true, inFile));
                }
                String known = existing.tenantsByPhone().get(p.phoneKey());
                if (known != null) {
                    if (!Values.nameKey(known).equals(Values.nameKey(p.tenantName()))) {
                        issues.add(new Issue("import.e.phoneTaken", "phone", true, known));
                    } else {
                        issues.add(new Issue("import.n.existingTenant", "tenant", false));
                    }
                } else {
                    newTenantPhones.add(p.phoneKey());
                }
                newLeases++;
            }
        }

        int problems = 0, included = 0;
        for (RowResult r : results) {
            if (r.included()) {
                included++;
                if (r.blocked()) {
                    problems++;
                }
            }
        }
        return new Review(results, newProperties, newSpaces, newTenantPhones.size(), newLeases, problems, included);
    }

    /** One row on its own. Adds the problems it finds; returns what could be read. */
    static Parsed parse(ImportRow r, List<Issue> issues, LocalDate today) {
        // ----- property -----
        String name = Values.clean(r.getProperty());
        if (name.isEmpty()) {
            issues.add(new Issue("import.e.property", "property", true));
        } else if (name.length() > 150) {
            issues.add(new Issue("import.e.tooLong", "property", true));
        }
        PropertyType type = Values.propertyType(r.getPropertyType());
        if (type == null) {
            issues.add(new Issue("import.e.type", "propertyType", true));
        }
        String address = blankToNull(r.getAddress());
        String city = blankToNull(r.getCity());
        if (address == null && city != null) {
            address = city;
        }
        if (address != null && address.length() > 255) {
            issues.add(new Issue("import.e.tooLong", "address", true));
        }
        if (city != null && city.length() > 80) {
            issues.add(new Issue("import.e.tooLong", "city", true));
        }

        // ----- space -----
        String label = blankToNull(r.getSpace());
        SpaceKind kind = null;
        RoomType roomType = null;
        if (type == PropertyType.HOUSE) {
            kind = SpaceKind.WHOLE;
            label = null;
        } else if (type != null) {
            boolean frame = "FRAME".equals(r.getSpaceType()) || Values.spaceKind(r.getSpaceType()) == SpaceKind.FRAME;
            roomType = Values.roomType(r.getSpaceType());
            kind = switch (type) {
                case COMMERCIAL -> SpaceKind.FRAME;
                case LAND -> SpaceKind.PLOT;
                case APARTMENT -> SpaceKind.ROOM;
                default -> frame ? SpaceKind.FRAME : roomType != null ? SpaceKind.ROOM : null;
            };
            if (kind == null) {
                issues.add(new Issue("import.e.kind", "spaceType", true));
            } else if (kind == SpaceKind.ROOM && roomType == null) {
                if (Values.blank(r.getSpaceType())) {
                    roomType = RoomType.SINGLE;
                } else {
                    issues.add(new Issue("import.e.roomType", "spaceType", true));
                }
            }
            if (kind == SpaceKind.FRAME || kind == SpaceKind.PLOT) {
                roomType = null;
            }
            if (label == null) {
                issues.add(new Issue("import.e.space", "space", true));
            } else if (label.length() > 40) {
                issues.add(new Issue("import.e.tooLong", "space", true));
            }
        }
        BigDecimal rent = null;
        if (!Values.blank(r.getRent())) {
            rent = Values.money(r.getRent());
            if (rent == null || rent.signum() <= 0) {
                issues.add(new Issue("import.e.amount", "rent", true));
                rent = null;
            }
        }

        // ----- tenant, lease, payments -----
        String tenantName = null, phone = null, phoneKey = null, email = null, language = null;
        LocalDate start = null, paidOn = null;
        Integer cycle = null;
        BigDecimal total = null;
        PaymentMethod method = null;
        String reference = null;
        if (r.hasTenant()) {
            tenantName = blankToNull(r.getTenant());
            if (tenantName == null) {
                issues.add(new Issue("import.e.tenantName", "tenant", true));
            } else if (tenantName.length() > 120) {
                issues.add(new Issue("import.e.tooLong", "tenant", true));
            }
            phone = Values.blank(r.getPhone()) ? null : Values.phone(r.getPhone());
            if (phone == null) {
                issues.add(new Issue("import.e.phone", "phone", true));
            } else if (!PHONE.matcher(phone).matches()) {
                issues.add(new Issue("import.e.phoneBad", "phone", true));
            } else {
                phoneKey = Values.phoneKey(phone);
            }
            email = blankToNull(r.getEmail());
            if (email != null && (!EMAIL.matcher(email).matches() || email.length() > 150)) {
                issues.add(new Issue("import.e.email", "email", true));
            }
            language = Values.blank(r.getLanguage()) ? "sw" : Values.language(r.getLanguage());
            if (language == null) {
                issues.add(new Issue("import.e.language", "language", true));
            }
            start = Values.date(r.getStartDate());
            if (start == null) {
                issues.add(new Issue(Values.blank(r.getStartDate()) ? "import.e.start" : "import.e.date", "startDate", true));
            } else if (start.isAfter(today.plusYears(1)) || start.isBefore(today.minusYears(30))) {
                issues.add(new Issue("import.e.date", "startDate", true));
            }
            cycle = Values.cycle(r.getCycle());
            if (cycle == null) {
                issues.add(new Issue("import.e.cycle", "cycle", true));
            } else if (r.isCycleAssumed() && cycle == 1) {
                issues.add(new Issue("import.n.cycleAssumed", "cycle", false));
            }

            BigDecimal paidAmount = null;
            if (!Values.blank(r.getAmountPaid())) {
                paidAmount = Values.money(r.getAmountPaid());
                if (paidAmount == null || paidAmount.signum() < 0) {
                    issues.add(new Issue("import.e.amount", "amountPaid", true));
                    paidAmount = null;
                }
            }
            LocalDate until = null;
            if (!Values.blank(r.getPaidUntil())) {
                until = Values.date(r.getPaidUntil());
                if (until == null) {
                    issues.add(new Issue("import.e.date", "paidUntil", true));
                } else if (start != null && until.isBefore(start.minusDays(1))) {
                    issues.add(new Issue("import.e.paidBeforeStart", "paidUntil", true));
                    until = null;
                }
            }
            if (paidAmount != null) {
                total = paidAmount;
            } else if (until != null && start != null && rent != null) {
                total = rent.multiply(BigDecimal.valueOf(monthsCovered(start, until)));
            } else if (until != null && rent == null) {
                issues.add(new Issue("import.e.rentNeeded", "rent", true));
            }
            if (total != null && total.signum() == 0) {
                total = null;
            }
            if (total != null) {
                if (!Values.blank(r.getLastPaidOn())) {
                    paidOn = Values.date(r.getLastPaidOn());
                    if (paidOn == null) {
                        issues.add(new Issue("import.e.date", "lastPaidOn", true));
                    } else if (paidOn.isAfter(today)) {
                        issues.add(new Issue("import.e.future", "lastPaidOn", true));
                    }
                }
                if (paidOn == null && start != null) {
                    paidOn = start.isAfter(today) ? today : start;
                }
                method = Values.blank(r.getMethod()) ? PaymentMethod.CASH : Values.method(r.getMethod());
                if (method == null) {
                    issues.add(new Issue("import.e.method", "method", true));
                }
                reference = blankToNull(r.getReference());
                if (reference != null && reference.length() > 60) {
                    issues.add(new Issue("import.e.tooLong", "reference", true));
                }
            }
        }
        String key = name.isEmpty() ? null : Values.nameKey(name);
        return new Parsed(name.isEmpty() ? null : name, key, type, address, city, label, kind, roomType, rent,
                tenantName, phone, phoneKey, email, language, start, cycle, total, paidOn, method, reference);
    }

    /** Whole months from the start to the day after "paid until": 1 Jul → 31 Dec is 6. Rounded to the nearest month. */
    static long monthsCovered(LocalDate start, LocalDate paidUntil) {
        LocalDate end = paidUntil.plusDays(1);
        long months = ChronoUnit.MONTHS.between(start, end);
        LocalDate after = start.plusMonths(months);
        long spare = ChronoUnit.DAYS.between(after, end);
        if (spare >= 15) {
            months++;
        }
        return Math.max(0, months);
    }

    private static String blankToNull(String s) {
        return Values.blank(s) ? null : Values.clean(s);
    }
}
