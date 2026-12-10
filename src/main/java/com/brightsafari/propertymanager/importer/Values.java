package com.brightsafari.propertymanager.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.RoomType;
import com.brightsafari.propertymanager.domain.SpaceKind;

/**
 * Reads the loose values landlords type into spreadsheets ("450,000", "TSh 1.2M", "5/12/2026", "kila mwezi",
 * "Tigo Pesa", "chumba na sebule") into the app's types. Every method returns null when it cannot tell,
 * so the review screen can ask the landlord instead of guessing.
 */
public final class Values {

    private Values() {}

    public static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('\u00a0', ' ').strip().replaceAll("\\s+", " ");
    }

    private static String key(String s) {
        return clean(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
    }

    // ---------------------------------------------------------------- money

    private static final Pattern MONEY = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*(k|m|mil|million|milioni|elfu)?$");

    /** "450,000", "TZS 450 000", "450000.00", "450k", "1.2M", "1,2 milioni" → amount; null if unreadable. */
    public static BigDecimal money(String raw) {
        if (blank(raw)) {
            return null;
        }
        String s = clean(raw).toLowerCase(Locale.ROOT)
                .replaceAll("^(tzs|tsh|tshs|sh|shs)\\.?\\s*", "")
                .replaceAll("\\s*(tzs|tsh|tshs|/=|/-|=)$", "")
                .replace(" ", "");
        // "1,2m" uses a decimal comma; "450,000" uses commas for thousands.
        if (s.matches("^\\d+,\\d{1,2}(k|m|mil|million|milioni)$")) {
            s = s.replace(',', '.');
        } else {
            s = s.replace(",", "");
        }
        if (s.matches("^\\d+\\.\\d{3}(\\.\\d{3})*$")) { // 450.000 written with dots for thousands
            s = s.replace(".", "");
        }
        Matcher m = MONEY.matcher(s);
        if (!m.matches()) {
            return null;
        }
        BigDecimal v = new BigDecimal(m.group(1));
        String unit = m.group(2);
        if (unit != null) {
            v = v.multiply(switch (unit) {
                case "k", "elfu" -> BigDecimal.valueOf(1_000);
                default -> BigDecimal.valueOf(1_000_000);
            });
        }
        return v.stripTrailingZeros().scale() < 0 ? v.setScale(0) : v.stripTrailingZeros();
    }

    /** A money value as plain digits for the review form ("450000"), or the raw text if unreadable. */
    public static String moneyText(String raw) {
        BigDecimal v = money(raw);
        return v == null ? clean(raw) : v.toPlainString();
    }

    // ---------------------------------------------------------------- dates

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("januari", 1), Map.entry("feb", 2), Map.entry("februari", 2),
            Map.entry("mar", 3), Map.entry("machi", 3), Map.entry("apr", 4), Map.entry("aprili", 4),
            Map.entry("may", 5), Map.entry("mei", 5), Map.entry("jun", 6), Map.entry("juni", 6),
            Map.entry("jul", 7), Map.entry("julai", 7), Map.entry("aug", 8), Map.entry("agosti", 8),
            Map.entry("sep", 9), Map.entry("sept", 9), Map.entry("septemba", 9), Map.entry("oct", 10),
            Map.entry("okt", 10), Map.entry("oktoba", 10), Map.entry("nov", 11), Map.entry("novemba", 11),
            Map.entry("dec", 12), Map.entry("des", 12), Map.entry("desemba", 12));

    private static final List<DateTimeFormatter> NUMERIC = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            pattern("d/M/uuuu"), pattern("d-M-uuuu"), pattern("d.M.uuuu"),
            pattern("d/M/uu"), pattern("d-M-uu"), pattern("uuuu/M/d"));

    private static DateTimeFormatter pattern(String p) {
        return new DateTimeFormatterBuilder().appendPattern(p)
                .parseDefaulting(ChronoField.ERA, 1).toFormatter(Locale.ROOT)
                .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    }

    /**
     * Tanzanian order (day first): "5/12/2026", "05-12-26", "2026-12-05", "5 Dec 2026", "5 Desemba 2026",
     * "December 5, 2026", or a month alone ("Dec 2026" → the 1st). Null if unreadable.
     */
    public static LocalDate date(String raw) {
        if (blank(raw)) {
            return null;
        }
        String s = clean(raw);
        if (s.length() > 10 && s.charAt(10) == 'T') { // 2026-12-05T00:00
            s = s.substring(0, 10);
        }
        for (DateTimeFormatter f : NUMERIC) {
            try {
                return LocalDate.parse(s, f);
            } catch (DateTimeParseException ignored) {
                // try the next shape
            }
        }
        // Words: day, month name and year in any order.
        String[] parts = s.toLowerCase(Locale.ROOT).replaceAll("(?<=\\d)(st|nd|rd|th)\\b", "")
                .split("[\\s,./-]+");
        Integer day = null, month = null, year = null;
        for (String p : parts) {
            if (p.isEmpty() || p.equals("tarehe")) {
                continue;
            }
            if (p.matches("\\d{4}")) {
                year = Integer.parseInt(p);
            } else if (p.matches("\\d{1,2}") && day == null) {
                day = Integer.parseInt(p);
            } else if (month == null && p.length() >= 3) {
                Integer m = MONTHS.get(p);
                if (m == null) {
                    m = MONTHS.get(p.substring(0, 3));
                }
                if (m == null) {
                    return null;
                }
                month = m;
            } else {
                return null;
            }
        }
        if (month == null || year == null) {
            return null;
        }
        try {
            return LocalDate.of(year, month, day == null ? 1 : day);
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    public static String dateText(String raw) {
        LocalDate d = date(raw);
        return d == null ? clean(raw) : d.toString();
    }

    // ---------------------------------------------------------------- choices

    public static PropertyType propertyType(String raw) {
        String k = key(raw);
        if (k.isEmpty()) {
            return null;
        }
        for (PropertyType t : PropertyType.values()) {
            if (k.equals(t.name().toLowerCase(Locale.ROOT))) {
                return t;
            }
        }
        if (k.matches(".*\\b(land|plots?|kiwanja|viwanja|shamba|mashamba|ardhi|acres?|ekari|parking|yard)\\b.*")) {
            return PropertyType.LAND;
        }
        if (k.matches(".*\\b(mixed|mchanganyiko)\\b.*")) {
            return PropertyType.MIXED;
        }
        if (k.matches(".*\\b(plaza|commercial|frames?|fremu|shops?|maduka|duka|biashara|offices?|ofisi)\\b.*")) {
            return PropertyType.COMMERCIAL;
        }
        if (k.matches(".*\\b(apartments?|flats?|rooms?|vyumba|chumba|block|hostel|ya kupanga|kupanga|ghorofa)\\b.*")) {
            return PropertyType.APARTMENT;
        }
        if (k.matches(".*\\b(house|home|nyumba|whole|nzima|villa|bungalow)\\b.*")) {
            return PropertyType.HOUSE;
        }
        return null;
    }

    public static SpaceKind spaceKind(String raw) {
        String k = key(raw);
        if (k.matches(".*\\b(plots?|kiwanja|viwanja|shamba|land|ardhi)\\b.*")) {
            return SpaceKind.PLOT;
        }
        if (k.matches(".*\\b(frames?|fremu|shops?|duka|maduka|office|ofisi|stall|kibanda)\\b.*")) {
            return SpaceKind.FRAME;
        }
        if (k.matches(".*\\b(rooms?|chumba|vyumba|flat|apartment|master|single|singo|self)\\b.*")) {
            return SpaceKind.ROOM;
        }
        return null;
    }

    public static RoomType roomType(String raw) {
        String k = key(raw);
        if (k.isEmpty()) {
            return null;
        }
        for (RoomType t : RoomType.values()) {
            if (k.replace(" ", "_").equals(t.name().toLowerCase(Locale.ROOT))) {
                return t;
            }
        }
        if (k.matches(".*\\b(flat|fleti|apartment|bedrooms?|vyumba \\d)\\b.*")) {
            return RoomType.FLAT;
        }
        if (k.matches(".*\\b(sitting|sebule|sebuleni|na sebule|living)\\b.*")) {
            return RoomType.ROOM_SITTING;
        }
        if (k.matches(".*\\b(self|master|contained|choo ndani|ensuite)\\b.*")) {
            return RoomType.SELF_CONTAINED;
        }
        if (k.matches(".*\\b(single|singo|chumba|room|kimoja)\\b.*")) {
            return RoomType.SINGLE;
        }
        return null;
    }

    /** "sw" or "en", or null. */
    public static String language(String raw) {
        String k = key(raw);
        if (k.matches("(sw|swa|swahili|kiswahili|ki swahili)")) {
            return "sw";
        }
        if (k.matches("(en|eng|english|kiingereza)")) {
            return "en";
        }
        return null;
    }

    public static PaymentMethod method(String raw) {
        String k = key(raw).replace(" ", "");
        if (k.isEmpty()) {
            return null;
        }
        if (k.contains("mpesa") || k.contains("vodacom") || k.equals("mpsa")) {
            return PaymentMethod.MPESA;
        }
        if (k.contains("tigo") || k.contains("mixx") || k.contains("yas")) {
            return PaymentMethod.TIGOPESA;
        }
        if (k.contains("airtel")) {
            return PaymentMethod.AIRTEL;
        }
        if (k.contains("halo")) {
            return PaymentMethod.HALOPESA;
        }
        if (k.contains("bank") || k.contains("benki") || k.contains("crdb") || k.contains("nmb") || k.contains("nbc")
                || k.contains("transfer") || k.contains("cheque") || k.contains("hundi")) {
            return PaymentMethod.BANK;
        }
        if (k.contains("cash") || k.contains("taslimu") || k.contains("mkononi") || k.contains("fedha")) {
            return PaymentMethod.CASH;
        }
        for (PaymentMethod m : PaymentMethod.values()) {
            if (k.equals(m.name().toLowerCase(Locale.ROOT))) {
                return m;
            }
        }
        return null;
    }

    /** 1, 3, 6 or 12; also "monthly", "kila mwezi", "quarterly", "miezi 6", "yearly", "mwaka". Null if unclear. */
    public static Integer cycle(String raw) {
        String k = key(raw);
        if (k.isEmpty()) {
            return null;
        }
        if (k.matches(".*\\b(half|nusu)\\b.*")) {
            return 6;
        }
        if (k.matches(".*\\b(years?|yearly|annual|annually|mwaka)\\b.*")) { // "1 year", "kila mwaka"
            return 12;
        }
        if (k.matches(".*\\b(quarter|quarterly|robo)\\b.*")) {
            return 3;
        }
        Matcher n = Pattern.compile("\\b(1|3|6|12)\\b").matcher(k);
        if (n.find()) {
            return Integer.parseInt(n.group(1));
        }
        if (k.matches(".*\\b(month|monthly|mwezi)\\b.*")) {
            return 1;
        }
        return null;
    }

    /** Includes a lost leading zero (Excel turns 0712345678 into 712345678). Returns the cleaned phone. */
    public static String phone(String raw) {
        if (blank(raw)) {
            return "";
        }
        String s = clean(raw).replaceAll("[()\\-.\\u2013/]", " ").replaceAll("\\s+", " ").strip();
        if (s.matches("\\d+\\.0")) {
            s = s.substring(0, s.length() - 2);
        }
        String digits = s.replaceAll("\\D", "");
        if (!s.startsWith("+") && digits.length() == 9 && (digits.startsWith("6") || digits.startsWith("7"))) {
            return "0" + digits;
        }
        if (!s.startsWith("+") && digits.length() == 12 && digits.startsWith("255")) {
            return "+" + digits;
        }
        return s;
    }

    /** The same person written differently: "+255 712 345 678", "0712345678" → "0712345678". */
    public static String phoneKey(String raw) {
        String digits = phone(raw).replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("255")) {
            return "0" + digits.substring(3);
        }
        return digits;
    }

    /** Case and spacing do not make a different place: "Sinza  plaza" = "Sinza Plaza". */
    public static String nameKey(String raw) {
        return clean(raw).toLowerCase(Locale.ROOT);
    }
}
