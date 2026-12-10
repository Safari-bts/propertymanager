package com.brightsafari.propertymanager.importer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads spreadsheets laid out like our template (or close to it: any column order, English or Kiswahili
 * headings, the common alternative names). No AI is involved. A sheet only counts if a heading row names
 * the property and at least the room/frame or the tenant, so a landlord's own free-form sheet goes to Claude instead.
 */
public final class TemplateParser {

    /** Sheets that hold instructions or examples, never data. */
    private static final Set<String> SKIPPED_SHEETS = Set.of("help", "maelezo", "example", "examples", "mfano", "instructions");

    private static final int HEADER_SEARCH_ROWS = 10;

    private TemplateParser() {}

    /** The rows of every sheet that has a recognisable heading row; empty if no sheet does. */
    public static Optional<List<ImportRow>> parse(List<ImportFiles.Table> tables) {
        List<ImportRow> all = new ArrayList<>();
        boolean found = false;
        for (ImportFiles.Table t : tables) {
            if (SKIPPED_SHEETS.contains(t.name().strip().toLowerCase(Locale.ROOT))) {
                continue;
            }
            Optional<List<ImportRow>> rows = parse(t);
            if (rows.isPresent()) {
                found = true;
                all.addAll(rows.get());
            }
        }
        return found ? Optional.of(all) : Optional.empty();
    }

    static Optional<List<ImportRow>> parse(ImportFiles.Table table) {
        List<List<String>> rows = table.rows();
        for (int h = 0; h < Math.min(HEADER_SEARCH_ROWS, rows.size()); h++) {
            Map<Column, Integer> columns = headings(rows.get(h));
            if (columns.containsKey(Column.PROPERTY)
                    && (columns.containsKey(Column.SPACE) || columns.containsKey(Column.TENANT))
                    && columns.size() >= 3) {
                return Optional.of(read(rows.subList(h + 1, rows.size()), columns));
            }
        }
        return Optional.empty();
    }

    private static Map<Column, Integer> headings(List<String> row) {
        Map<Column, Integer> found = new EnumMap<>(Column.class);
        for (int i = 0; i < row.size(); i++) {
            Column c = Column.forHeading(row.get(i));
            if (c != null) {
                found.putIfAbsent(c, i); // the first column with a name wins
            }
        }
        return found;
    }

    private static List<ImportRow> read(List<List<String>> body, Map<Column, Integer> columns) {
        List<ImportRow> out = new ArrayList<>();
        String lastProperty = "", lastType = "", lastAddress = "", lastCity = "";
        for (List<String> cells : body) {
            ImportRow row = new ImportRow();
            columns.forEach((c, i) -> c.set(row, i < cells.size() ? Values.clean(cells.get(i)) : ""));
            if (row.isEmpty()) {
                continue;
            }
            // Landlords often write the building once and leave the cells below it empty (or merged).
            if (Values.blank(row.getProperty())) {
                row.setProperty(lastProperty);
                if (Values.blank(row.getPropertyType())) {
                    row.setPropertyType(lastType);
                }
                if (Values.blank(row.getAddress())) {
                    row.setAddress(lastAddress);
                }
                if (Values.blank(row.getCity())) {
                    row.setCity(lastCity);
                }
            }
            lastProperty = row.getProperty();
            lastType = row.getPropertyType();
            lastAddress = row.getAddress();
            lastCity = row.getCity();
            out.add(tidy(row));
        }
        return out;
    }

    /** Puts recognisable values in the app's own form, so the review screen shows them cleanly. */
    static ImportRow tidy(ImportRow r) {
        r.setRent(Values.moneyText(r.getRent()));
        r.setAmountPaid(Values.moneyText(r.getAmountPaid()));
        r.setPhone(Values.phone(r.getPhone()));
        r.setStartDate(Values.dateText(r.getStartDate()));
        r.setPaidUntil(Values.dateText(r.getPaidUntil()));
        r.setLastPaidOn(Values.dateText(r.getLastPaidOn()));
        var type = Values.propertyType(r.getPropertyType());
        if (type != null) {
            r.setPropertyType(type.name());
        }
        var cycle = Values.cycle(r.getCycle());
        if (cycle != null) {
            r.setCycle(cycle.toString());
        }
        var lang = Values.language(r.getLanguage());
        if (lang != null) {
            r.setLanguage(lang);
        }
        var method = Values.method(r.getMethod());
        if (method != null) {
            r.setMethod(method.name());
        }
        var kind = Values.spaceKind(r.getSpaceType());
        var room = Values.roomType(r.getSpaceType());
        if (kind == com.brightsafari.propertymanager.domain.SpaceKind.FRAME) {
            r.setSpaceType("FRAME");
        } else if (kind == com.brightsafari.propertymanager.domain.SpaceKind.PLOT) {
            r.setSpaceType("PLOT");
        } else if (room != null) {
            r.setSpaceType(room.name());
        }
        return r;
    }
}
