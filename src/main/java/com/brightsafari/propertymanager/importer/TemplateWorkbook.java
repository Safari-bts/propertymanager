package com.brightsafari.propertymanager.importer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * The spreadsheet template landlords download, in English or Kiswahili: an empty data sheet with drop-down
 * lists, an example sheet and a help sheet. The parser skips the example and help sheets.
 */
public final class TemplateWorkbook {

    private static final int DATA_ROWS = 500;

    private TemplateWorkbook() {}

    public static byte[] build(String language) {
        boolean sw = "sw".equals(language);
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = headStyle(wb);
            CellStyle text = wb.createCellStyle();
            text.setDataFormat(wb.createDataFormat().getFormat("@")); // keeps 07… phone numbers as typed

            Sheet data = wb.createSheet(sw ? "Data" : "Data");
            writeHeadings(data, head, language);
            for (Column c : Column.values()) {
                data.setDefaultColumnStyle(c.ordinal(), text);
            }
            dropDowns(data, sw);

            Sheet example = wb.createSheet(sw ? "Mfano" : "Example");
            writeHeadings(example, head, language);
            List<List<String>> rows = sw ? EXAMPLE_SW : EXAMPLE_EN;
            for (int i = 0; i < rows.size(); i++) {
                Row r = example.createRow(i + 1);
                for (int c = 0; c < rows.get(i).size(); c++) {
                    r.createCell(c).setCellValue(rows.get(i).get(c));
                }
            }

            Sheet help = wb.createSheet(sw ? "Maelezo" : "Help");
            help.setColumnWidth(0, 30 * 256);
            help.setColumnWidth(1, 90 * 256);
            List<String[]> lines = sw ? HELP_SW : HELP_EN;
            for (int i = 0; i < lines.size(); i++) {
                Row r = help.createRow(i);
                r.createCell(0).setCellValue(lines.get(i)[0]);
                r.createCell(1).setCellValue(lines.get(i)[1]);
                if (i == 0) {
                    r.getCell(0).setCellStyle(head);
                    r.getCell(1).setCellStyle(head);
                }
            }

            wb.setActiveSheet(0);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CellStyle headStyle(XSSFWorkbook wb) {
        Font bold = wb.createFont();
        bold.setBold(true);
        bold.setColor(IndexedColors.WHITE.getIndex());
        CellStyle s = wb.createCellStyle();
        s.setFont(bold);
        s.setFillForegroundColor(IndexedColors.SEA_GREEN.getIndex());
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.setBorderBottom(BorderStyle.THIN);
        s.setWrapText(true);
        return s;
    }

    private static void writeHeadings(Sheet sheet, CellStyle head, String language) {
        Row r = sheet.createRow(0);
        r.setHeightInPoints(32);
        for (Column c : Column.values()) {
            r.createCell(c.ordinal()).setCellValue(c.heading(language));
            r.getCell(c.ordinal()).setCellStyle(head);
            sheet.setColumnWidth(c.ordinal(), (c == Column.PROPERTY || c == Column.TENANT || c == Column.ADDRESS ? 24 : 16) * 256);
        }
        sheet.createFreezePane(0, 1);
    }

    private static void dropDowns(Sheet sheet, boolean sw) {
        list(sheet, Column.PROPERTY_TYPE, sw
                ? new String[] {"Nyumba ya kupanga (vyumba)", "Fremu za biashara", "Nyumba nzima", "Mchanganyiko", "Kiwanja / shamba"}
                : new String[] {"Apartment (rooms)", "Commercial (frames)", "Whole house", "Mixed", "Land (plots)"});
        list(sheet, Column.SPACE_TYPE, sw
                ? new String[] {"Chumba singo", "Master (self-contained)", "Chumba na sebule", "Fleti", "Fremu", "Kiwanja"}
                : new String[] {"Single room", "Self-contained", "Room & sitting room", "Flat", "Frame", "Plot"});
        list(sheet, Column.LANGUAGE, new String[] {"sw", "en"});
        list(sheet, Column.CYCLE, new String[] {"1", "3", "6", "12"});
        list(sheet, Column.METHOD, sw
                ? new String[] {"M-Pesa", "Mixx by Yas (Tigo Pesa)", "Airtel Money", "HaloPesa", "Benki", "Taslimu"}
                : new String[] {"M-Pesa", "Mixx by Yas (Tigo Pesa)", "Airtel Money", "HaloPesa", "Bank", "Cash"});
    }

    private static void list(Sheet sheet, Column c, String[] values) {
        DataValidationHelper h = sheet.getDataValidationHelper();
        DataValidation v = h.createValidation(h.createExplicitListConstraint(values),
                new CellRangeAddressList(1, DATA_ROWS, c.ordinal(), c.ordinal()));
        v.setShowErrorBox(false); // a suggestion list, not a rule: the review screen reads other spellings too
        sheet.addValidationData(v);
    }

    // Invented examples. The 0700 range is not issued by any Tanzanian network.
    private static final List<List<String>> EXAMPLE_EN = List.of(
            List.of("Kariakoo Plaza", "Commercial (frames)", "Msimbazi Street", "Dar es Salaam", "F1", "Frame", "400000",
                    "Asha Mussa", "0700000201", "", "sw", "2026-07-01", "6", "2026-12-31", "", "2026-07-01", "M-Pesa", "QK12AB34CD"),
            List.of("Kariakoo Plaza", "", "", "", "F2", "Frame", "350000"),
            List.of("Kijitonyama Rooms", "Apartment (rooms)", "Kijitonyama", "Dar es Salaam", "A1", "Single room", "150000",
                    "Peter Mollel", "0700000202", "", "en", "2026-10-15", "1", "", "300000", "2026-11-15", "Cash", ""),
            List.of("Nyumba ya Tegeta", "Whole house", "Tegeta", "Dar es Salaam", "", "", "900000",
                    "Mary Shayo", "0700000203", "", "sw", "2026-01-05", "12", "2027-01-04", "", "2026-01-05", "Bank", "BANK-00123"));

    private static final List<List<String>> EXAMPLE_SW = List.of(
            List.of("Kariakoo Plaza", "Fremu za biashara", "Mtaa wa Msimbazi", "Dar es Salaam", "F1", "Fremu", "400000",
                    "Asha Mussa", "0700000201", "", "sw", "2026-07-01", "6", "2026-12-31", "", "2026-07-01", "M-Pesa", "QK12AB34CD"),
            List.of("Kariakoo Plaza", "", "", "", "F2", "Fremu", "350000"),
            List.of("Vyumba vya Kijitonyama", "Nyumba ya kupanga (vyumba)", "Kijitonyama", "Dar es Salaam", "A1", "Chumba singo", "150000",
                    "Peter Mollel", "0700000202", "", "en", "2026-10-15", "1", "", "300000", "2026-11-15", "Taslimu", ""),
            List.of("Nyumba ya Tegeta", "Nyumba nzima", "Tegeta", "Dar es Salaam", "", "", "900000",
                    "Mary Shayo", "0700000203", "", "sw", "2026-01-05", "12", "2027-01-04", "", "2026-01-05", "Benki", "BANK-00123"));

    private static final List<String[]> HELP_EN = List.of(
            new String[] {"Column", "What to write"},
            new String[] {"One row", "One room, frame or plot (or one whole house). A vacant space: leave the tenant columns empty."},
            new String[] {"Property", "The building's name. You can write it once and leave the cells below it empty."},
            new String[] {"Property type", "Apartment (rooms), Commercial (frames), Whole house, Mixed or Land (plots)."},
            new String[] {"Room / frame", "Its number, e.g. A1, F3 or Plot 2. Leave empty for a whole house."},
            new String[] {"Space type", "Single room, Self-contained, Room & sitting room, Flat, Frame or Plot."},
            new String[] {"Monthly rent (TZS)", "Rent for one month, e.g. 150000."},
            new String[] {"Tenant, phone", "Name and phone, e.g. 0712 345 678. One tenant renting two spaces: two rows, same phone."},
            new String[] {"Language (sw/en)", "The language for this tenant's reminders. Empty = Kiswahili."},
            new String[] {"Start date", "When the tenant moved in, e.g. 2026-07-01 or 1/7/2026 (day first)."},
            new String[] {"Pays every (months)", "1, 3, 6 or 12."},
            new String[] {"Paid until", "The last day already paid for, e.g. 2026-12-31. Or fill \"Total paid so far\" instead."},
            new String[] {"Total paid so far", "All the rent paid since the start date."},
            new String[] {"Last payment, paid by, reference", "Optional details of the latest payment (M-Pesa, Bank, Cash…)."},
            new String[] {"Then", "Save, and upload this file on the Import page. You will check every row before anything is saved."});

    private static final List<String[]> HELP_SW = List.of(
            new String[] {"Safu", "Uandike nini"},
            new String[] {"Mstari mmoja", "Chumba, fremu au kiwanja kimoja (au nyumba nzima moja). Kama hakina mpangaji, acha safu za mpangaji wazi."},
            new String[] {"Jengo", "Jina la jengo. Unaweza kuliandika mara moja na kuacha visanduku vya chini wazi."},
            new String[] {"Aina ya jengo", "Nyumba ya kupanga (vyumba), Fremu za biashara, Nyumba nzima, Mchanganyiko au Kiwanja / shamba."},
            new String[] {"Chumba / fremu", "Namba yake, mfano A1, F3 au Kiwanja 2. Acha wazi kwa nyumba nzima."},
            new String[] {"Aina ya chumba", "Chumba singo, Master (self-contained), Chumba na sebule, Fleti, Fremu au Kiwanja."},
            new String[] {"Kodi kwa mwezi (TZS)", "Kodi ya mwezi mmoja, mfano 150000."},
            new String[] {"Mpangaji, simu", "Jina na simu, mfano 0712 345 678. Mpangaji mwenye nafasi mbili: mistari miwili, simu ileile."},
            new String[] {"Lugha (sw/en)", "Lugha ya vikumbusho vya mpangaji huyu. Wazi = Kiswahili."},
            new String[] {"Tarehe ya kuanza", "Alipoingia, mfano 2026-07-01 au 1/7/2026 (siku kwanza)."},
            new String[] {"Analipa kila (miezi)", "1, 3, 6 au 12."},
            new String[] {"Amelipa hadi", "Siku ya mwisho aliyoilipia, mfano 2026-12-31. Au jaza \"Jumla aliyolipa\" badala yake."},
            new String[] {"Jumla aliyolipa", "Kodi yote aliyolipa tangu tarehe ya kuanza."},
            new String[] {"Malipo ya mwisho, amelipa kwa, kumbukumbu", "Si lazima: taarifa za malipo ya mwisho (M-Pesa, Benki, Taslimu…)."},
            new String[] {"Kisha", "Hifadhi, kisha pakia faili hili kwenye ukurasa wa Kuingiza. Utakagua kila mstari kabla ya kuhifadhi."});
}
