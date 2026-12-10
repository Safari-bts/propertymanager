package com.brightsafari.propertymanager.account;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.sql.ResultSetMetaData;
import java.util.List;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Download my data": everything stored for one landlord, as an Excel workbook with one sheet per kind of record.
 * Each query names the landlord explicitly. The password hash and internal columns are left out.
 * Text is written as text cells, so nothing in it can run as a spreadsheet formula.
 */
@Service
public class DataExport {

    private record Part(String sheet, String sql) {}

    private static final List<Part> PARTS = List.of(
            new Part("Account", """
                    SELECT id, full_name, email, phone, preferred_locale, currency, created_at, email_verified_at,
                           last_login_at, password_changed_at, terms_accepted_at, terms_version, digest_enabled
                    FROM landlords WHERE id = ?"""),
            new Part("Properties", "SELECT * FROM properties WHERE landlord_id = ? ORDER BY id"),
            new Part("Spaces", "SELECT * FROM units WHERE landlord_id = ? ORDER BY property_id, id"),
            new Part("Tenants", "SELECT * FROM tenants WHERE landlord_id = ? ORDER BY id"),
            new Part("Leases", "SELECT * FROM leases WHERE landlord_id = ? ORDER BY id"),
            new Part("Payments", "SELECT * FROM payments WHERE landlord_id = ? ORDER BY paid_on, id"),
            new Part("Repairs", "SELECT * FROM maintenance_requests WHERE landlord_id = ? ORDER BY id"),
            new Part("Reminders", "SELECT * FROM reminders WHERE landlord_id = ? ORDER BY id"),
            new Part("Bills", "SELECT * FROM bills WHERE landlord_id = ? ORDER BY id"),
            new Part("Bill payments", "SELECT * FROM bill_payments WHERE landlord_id = ? ORDER BY paid_on, id"));

    private static final Set<String> SKIP = Set.of("landlord_id", "password_hash", "version");

    private final JdbcTemplate jdbc;

    public DataExport(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public byte[] workbook(Long landlordId) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            head.setFont(bold);
            for (Part part : PARTS) {
                Sheet sheet = wb.createSheet(part.sheet());
                jdbc.query(part.sql(), rs -> {
                    ResultSetMetaData md = rs.getMetaData();
                    int r = 0;
                    while (rs.next()) {
                        if (r == 0) {
                            Row h = sheet.createRow(r++);
                            int c = 0;
                            for (int i = 1; i <= md.getColumnCount(); i++) {
                                if (!SKIP.contains(md.getColumnLabel(i))) {
                                    Cell cell = h.createCell(c++);
                                    cell.setCellValue(md.getColumnLabel(i));
                                    cell.setCellStyle(head);
                                }
                            }
                        }
                        Row row = sheet.createRow(r++);
                        int c = 0;
                        for (int i = 1; i <= md.getColumnCount(); i++) {
                            if (SKIP.contains(md.getColumnLabel(i))) {
                                continue;
                            }
                            Object v = rs.getObject(i);
                            Cell cell = row.createCell(c++);
                            if (v instanceof BigDecimal || v instanceof Integer || v instanceof Long
                                    || v instanceof Short) {
                                cell.setCellValue(((Number) v).doubleValue());
                            } else if (v != null) {
                                cell.setCellValue(String.valueOf(v));
                            }
                        }
                    }
                    if (r == 0) {
                        sheet.createRow(0).createCell(0).setCellValue("(none)");
                    }
                    return null;
                }, landlordId);
                sheet.createFreezePane(0, 1);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
