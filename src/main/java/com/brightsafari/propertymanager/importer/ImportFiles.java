package com.brightsafari.propertymanager.importer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

/** Turns uploaded files into tables of text (spreadsheets) or plain text (Word), with sensible size limits. */
public final class ImportFiles {

    /** What kind of file the landlord uploaded, by its extension. */
    public enum Kind {
        SPREADSHEET, CSV, WORD, PDF, IMAGE, TEXT;

        public static Kind of(String fileName) {
            String n = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
            if (n.endsWith(".xlsx") || n.endsWith(".xls") || n.endsWith(".xlsm")) {
                return SPREADSHEET;
            }
            if (n.endsWith(".csv")) {
                return CSV;
            }
            if (n.endsWith(".docx")) {
                return WORD;
            }
            if (n.endsWith(".pdf")) {
                return PDF;
            }
            if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")) {
                return IMAGE;
            }
            if (n.endsWith(".txt")) {
                return TEXT;
            }
            return null;
        }
    }

    /** A sheet as rows of cell text. */
    public record Table(String name, List<List<String>> rows) {}

    /** The file could not be opened (damaged, password-protected, or not what its name says). */
    public static class UnreadableFileException extends RuntimeException {
        public UnreadableFileException(Throwable cause) {
            super(cause);
        }
    }

    static final int MAX_ROWS = 2_000;
    static final int MAX_COLUMNS = 40;
    /** Enough for a few hundred rows; keeps a Claude request a sensible size. */
    public static final int MAX_TEXT = 120_000;

    private ImportFiles() {}

    // ---------------------------------------------------------------- spreadsheets

    public static List<Table> spreadsheet(byte[] bytes) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            DataFormatter fmt = new DataFormatter(Locale.ENGLISH);
            FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
            List<Table> tables = new ArrayList<>();
            for (Sheet sheet : wb) {
                if (wb.isSheetHidden(wb.getSheetIndex(sheet)) || wb.isSheetVeryHidden(wb.getSheetIndex(sheet))) {
                    continue;
                }
                List<List<String>> rows = new ArrayList<>();
                for (Row row : sheet) {
                    if (rows.size() >= MAX_ROWS) {
                        break;
                    }
                    List<String> cells = new ArrayList<>();
                    int last = Math.min(row.getLastCellNum(), MAX_COLUMNS);
                    for (int c = 0; c < last; c++) {
                        cells.add(cellText(row.getCell(c), fmt, eval));
                    }
                    rows.add(cells);
                }
                tables.add(new Table(sheet.getSheetName(), rows));
            }
            return tables;
        } catch (IOException | RuntimeException e) {
            throw new UnreadableFileException(e);
        }
    }

    private static String cellText(Cell cell, DataFormatter fmt, FormulaEvaluator eval) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? safeEvaluate(cell, eval) : cell.getCellType();
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate().toString(); // ISO, never ambiguous
        }
        if (type == CellType.NUMERIC) {
            double v = cell.getNumericCellValue();
            if (v == Math.rint(v) && Math.abs(v) < 1e15) {
                return Long.toString((long) v); // 450000, 712345678: no grouping, no ".0"
            }
            return Double.toString(v);
        }
        try {
            return Values.clean(fmt.formatCellValue(cell, eval));
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static CellType safeEvaluate(Cell cell, FormulaEvaluator eval) {
        try {
            return eval.evaluateFormulaCell(cell);
        } catch (RuntimeException e) {
            return cell.getCachedFormulaResultType();
        }
    }

    // ---------------------------------------------------------------- CSV

    /** RFC 4180 with the separator guessed from the first line (comma, semicolon or tab). */
    public static Table csv(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        String first = text.lines().findFirst().orElse("");
        char sep = count(first, ';') > count(first, ',') ? ';' : count(first, '\t') > count(first, ',') ? '\t' : ',';
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length() && rows.size() < MAX_ROWS; i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (ch == '"') {
                    quoted = false;
                } else {
                    cell.append(ch);
                }
            } else if (ch == '"' && cell.isEmpty()) {
                quoted = true;
            } else if (ch == sep) {
                row.add(Values.clean(cell.toString()));
                cell.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(Values.clean(cell.toString()));
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(ch);
            }
        }
        if (!cell.isEmpty() || !row.isEmpty()) {
            row.add(Values.clean(cell.toString()));
            rows.add(row);
        }
        return new Table("CSV", rows);
    }

    private static int count(String s, char c) {
        return (int) s.chars().filter(x -> x == c).count();
    }

    // ---------------------------------------------------------------- text for Claude

    /** Tables as plain text, one row per line with cells separated by " | ". Empty rows and cells are dropped. */
    public static String asText(List<Table> tables) {
        StringBuilder s = new StringBuilder();
        for (Table t : tables) {
            s.append("## Sheet: ").append(t.name()).append('\n');
            for (List<String> row : t.rows()) {
                if (row.stream().allMatch(String::isBlank)) {
                    continue;
                }
                s.append(String.join(" | ", trimTrailing(row))).append('\n');
                if (s.length() > MAX_TEXT) {
                    return s.substring(0, MAX_TEXT);
                }
            }
            s.append('\n');
        }
        return s.toString();
    }

    private static List<String> trimTrailing(List<String> row) {
        int end = row.size();
        while (end > 0 && row.get(end - 1).isBlank()) {
            end--;
        }
        return row.subList(0, end);
    }

    /** Paragraphs and tables of a .docx, in reading order. */
    public static String word(byte[] bytes) {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder s = new StringBuilder();
            for (IBodyElement el : doc.getBodyElements()) {
                if (el instanceof XWPFParagraph p) {
                    String text = Values.clean(p.getText());
                    if (!text.isEmpty()) {
                        s.append(text).append('\n');
                    }
                } else if (el instanceof XWPFTable table) {
                    for (XWPFTableRow row : table.getRows()) {
                        List<String> cells = new ArrayList<>();
                        for (XWPFTableCell cell : row.getTableCells()) {
                            cells.add(Values.clean(cell.getText()));
                        }
                        s.append(String.join(" | ", cells)).append('\n');
                    }
                    s.append('\n');
                }
                if (s.length() > MAX_TEXT) {
                    return s.substring(0, MAX_TEXT);
                }
            }
            return s.toString();
        } catch (IOException | RuntimeException e) {
            throw new UnreadableFileException(e);
        }
    }

    public static String plainText(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
    }
}
