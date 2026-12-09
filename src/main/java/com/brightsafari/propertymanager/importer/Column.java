package com.brightsafari.propertymanager.importer;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The columns of the import template, with their English and Kiswahili headings and the other headings
 * landlords commonly use for the same thing. The template parser accepts any of them, in any order.
 */
public enum Column {

    PROPERTY("Property", "Jengo", ImportRow::getProperty, ImportRow::setProperty,
            "property name", "building", "jina la jengo", "estate", "plaza", "nyumba", "mali"),
    PROPERTY_TYPE("Property type", "Aina ya jengo", ImportRow::getPropertyType, ImportRow::setPropertyType,
            "type", "building type", "aina", "aina ya nyumba", "aina ya mali"),
    ADDRESS("Address", "Anwani", ImportRow::getAddress, ImportRow::setAddress,
            "location", "street", "mtaa", "eneo", "mahali"),
    CITY("City", "Mji", ImportRow::getCity, ImportRow::setCity,
            "town", "region", "mkoa", "wilaya"),
    SPACE("Room / frame", "Chumba / fremu", ImportRow::getSpace, ImportRow::setSpace,
            "room", "frame", "unit", "room no", "room number", "frame no", "door", "door no", "house no", "fremu",
            "chumba", "namba ya chumba", "mlango", "space"),
    SPACE_TYPE("Space type", "Aina ya chumba", ImportRow::getSpaceType, ImportRow::setSpaceType,
            "room type", "unit type", "aina ya fremu", "aina ya nafasi"),
    RENT("Monthly rent (TZS)", "Kodi kwa mwezi (TZS)", ImportRow::getRent, ImportRow::setRent,
            "rent", "monthly rent", "rent per month", "kodi", "kodi ya mwezi", "kodi kwa mwezi", "rent amount"),
    TENANT("Tenant name", "Jina la mpangaji", ImportRow::getTenant, ImportRow::setTenant,
            "tenant", "mpangaji", "name", "jina", "full name", "tenant full name"),
    PHONE("Phone", "Simu", ImportRow::getPhone, ImportRow::setPhone,
            "phone number", "mobile", "tel", "telephone", "contact", "namba ya simu", "simu ya mpangaji"),
    EMAIL("Email", "Barua pepe", ImportRow::getEmail, ImportRow::setEmail,
            "e mail", "email address"),
    LANGUAGE("Language (sw/en)", "Lugha (sw/en)", ImportRow::getLanguage, ImportRow::setLanguage,
            "language", "lugha"),
    START_DATE("Start date", "Tarehe ya kuanza", ImportRow::getStartDate, ImportRow::setStartDate,
            "move in", "move in date", "lease start", "start", "date in", "tarehe ya kuingia", "alianza", "kuanzia"),
    CYCLE("Pays every (months)", "Analipa kila (miezi)", ImportRow::getCycle, ImportRow::setCycle,
            "cycle", "payment cycle", "months", "miezi", "frequency", "pays every", "analipa kila"),
    PAID_UNTIL("Paid until", "Amelipa hadi", ImportRow::getPaidUntil, ImportRow::setPaidUntil,
            "paid up to", "paid to", "paid through", "paid till", "amelipia hadi", "hadi"),
    AMOUNT_PAID("Total paid so far (TZS)", "Jumla aliyolipa (TZS)", ImportRow::getAmountPaid, ImportRow::setAmountPaid,
            "amount paid", "total paid", "paid", "paid amount", "kiasi alicholipa", "amelipa"),
    LAST_PAID_ON("Last payment date", "Tarehe ya malipo ya mwisho", ImportRow::getLastPaidOn, ImportRow::setLastPaidOn,
            "last paid", "last payment", "payment date", "date paid", "tarehe ya malipo"),
    METHOD("Paid by", "Amelipa kwa", ImportRow::getMethod, ImportRow::setMethod,
            "payment method", "method", "njia ya malipo", "paid via"),
    REFERENCE("Reference", "Kumbukumbu", ImportRow::getReference, ImportRow::setReference,
            "ref", "receipt", "receipt no", "transaction id", "transaction", "risiti", "muamala", "namba ya muamala");

    private final String english;
    private final String kiswahili;
    private final Function<ImportRow, String> getter;
    private final BiConsumer<ImportRow, String> setter;
    private final List<String> keys;

    Column(String english, String kiswahili, Function<ImportRow, String> getter, BiConsumer<ImportRow, String> setter,
           String... aliases) {
        this.english = english;
        this.kiswahili = kiswahili;
        this.getter = getter;
        this.setter = setter;
        List<String> all = new java.util.ArrayList<>(List.of(english, kiswahili));
        all.addAll(List.of(aliases));
        this.keys = all.stream().map(Column::key).distinct().toList();
    }

    public String heading(String language) {
        return "sw".equals(language) ? kiswahili : english;
    }

    public String get(ImportRow row) {
        return getter.apply(row);
    }

    public void set(ImportRow row, String value) {
        setter.accept(row, value);
    }

    /** "Monthly rent (TZS)" → "monthly rent"; "Room No." → "room no". */
    static String key(String heading) {
        return Values.clean(heading).toLowerCase(Locale.ROOT)
                .replaceAll("\\((tzs|tsh|sw/en|months|miezi)\\)", " ")
                .replaceAll("[^a-z0-9]+", " ").strip();
    }

    /** The column a heading names, or null. Exact names first, then the longest name the heading contains. */
    public static Column forHeading(String heading) {
        String k = key(heading);
        if (k.isEmpty()) {
            return null;
        }
        for (Column c : values()) {
            if (c.keys.contains(k)) {
                return c;
            }
        }
        Column best = null;
        int bestLength = 0;
        for (Column c : values()) {
            for (String alias : c.keys) {
                if (alias.length() > bestLength && alias.length() >= 4 && (" " + k + " ").contains(" " + alias + " ")) {
                    best = c;
                    bestLength = alias.length();
                }
            }
        }
        return best;
    }
}
