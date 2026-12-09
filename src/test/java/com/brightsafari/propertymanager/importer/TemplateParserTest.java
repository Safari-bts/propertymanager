package com.brightsafari.propertymanager.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class TemplateParserTest {

    /** The downloadable template, filled in by a landlord, reads back exactly; its example sheet is ignored. */
    @Test
    void readsItsOwnTemplateInKiswahili() throws Exception {
        byte[] template = TemplateWorkbook.build("sw");
        byte[] filled;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(template));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet data = wb.getSheetAt(0);
            assertThat(data.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Jengo");
            Row r = data.createRow(1);
            r.createCell(Column.PROPERTY.ordinal()).setCellValue("Mwenge Plaza");
            r.createCell(Column.PROPERTY_TYPE.ordinal()).setCellValue("Fremu za biashara");
            r.createCell(Column.ADDRESS.ordinal()).setCellValue("Mwenge");
            r.createCell(Column.SPACE.ordinal()).setCellValue("F1");
            r.createCell(Column.RENT.ordinal()).setCellValue(300000); // a number cell
            r.createCell(Column.TENANT.ordinal()).setCellValue("Neema Test");
            r.createCell(Column.PHONE.ordinal()).setCellValue(700000301); // Excel dropped the leading 0
            r.createCell(Column.START_DATE.ordinal()).setCellValue("1/7/2026");
            r.createCell(Column.CYCLE.ordinal()).setCellValue("6");
            r.createCell(Column.PAID_UNTIL.ordinal()).setCellValue("31/12/2026");
            r.createCell(Column.METHOD.ordinal()).setCellValue("Tigo Pesa");
            Row r2 = data.createRow(2); // same building, written once above
            r2.createCell(Column.SPACE.ordinal()).setCellValue("F2");
            r2.createCell(Column.RENT.ordinal()).setCellValue("250,000");
            wb.write(out);
            filled = out.toByteArray();
        }

        List<ImportRow> rows = TemplateParser.parse(ImportFiles.spreadsheet(filled)).orElseThrow();

        assertThat(rows).hasSize(2); // the "Mfano" (example) sheet is skipped
        ImportRow f1 = rows.get(0);
        assertThat(f1.getProperty()).isEqualTo("Mwenge Plaza");
        assertThat(f1.getPropertyType()).isEqualTo("COMMERCIAL");
        assertThat(f1.getRent()).isEqualTo("300000");
        assertThat(f1.getPhone()).isEqualTo("0700000301");
        assertThat(f1.getStartDate()).isEqualTo("2026-07-01");
        assertThat(f1.getPaidUntil()).isEqualTo("2026-12-31");
        assertThat(f1.getMethod()).isEqualTo("TIGOPESA");
        ImportRow f2 = rows.get(1);
        assertThat(f2.getProperty()).isEqualTo("Mwenge Plaza");
        assertThat(f2.getAddress()).isEqualTo("Mwenge");
        assertThat(f2.getRent()).isEqualTo("250000");
        assertThat(f2.hasTenant()).isFalse();
    }

    @Test
    void readsACsvWithItsOwnHeadingsInAnyOrder() {
        String csv = """
                Tenant;Phone;Building;Room No.;Rent;Move in date;Payment method
                Juma Test;0700000302;Block B;B1;120,000;05/11/2026;M-Pesa
                ;;Block B;B2;120,000;;
                """;
        List<ImportRow> rows = TemplateParser.parse(List.of(ImportFiles.csv(csv.getBytes(StandardCharsets.UTF_8))))
                .orElseThrow();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getTenant()).isEqualTo("Juma Test");
        assertThat(rows.get(0).getProperty()).isEqualTo("Block B");
        assertThat(rows.get(0).getSpace()).isEqualTo("B1");
        assertThat(rows.get(0).getRent()).isEqualTo("120000");
        assertThat(rows.get(0).getStartDate()).isEqualTo("2026-11-05");
        assertThat(rows.get(0).getMethod()).isEqualTo("MPESA");
        assertThat(rows.get(1).hasTenant()).isFalse();
    }

    @Test
    void aFreeFormSheetIsLeftForClaude() {
        String csv = """
                MY TENANTS 2026
                Asha - frame 3 - paid till March
                Peter room 2 owes 2 months
                """;
        assertThat(TemplateParser.parse(List.of(ImportFiles.csv(csv.getBytes(StandardCharsets.UTF_8))))).isEmpty();
    }
}
