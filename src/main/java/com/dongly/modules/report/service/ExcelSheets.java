package com.dongly.modules.report.service;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.function.Consumer;

/** Kiểu trình bày chung của các file Excel. */
final class ExcelSheets {

    static final String MONEY = "#,##0";
    static final String DATE = "dd/mm/yyyy";
    private static final String DATE_TIME = "dd/mm/yyyy hh:mm";
    private static final String HEADER_COLOR = "E1141C";

    private ExcelSheets() {
    }

    static byte[] build(Consumer<Workbook> content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook workbook = new Workbook(out, "Dong Ly", "1.0")) {
            content.accept(workbook);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    static void title(Worksheet sheet, String... lines) {
        for (int row = 0; row < lines.length; row++) {
            sheet.value(row, 0, lines[row]);
        }
        sheet.style(0, 0).bold().fontSize(14).set();
    }

    static void header(Worksheet sheet, int row, String... names) {
        for (int column = 0; column < names.length; column++) {
            sheet.value(row, column, names[column]);
        }
        sheet.range(row, 0, row, names.length - 1).style().bold().fontColor("FFFFFF").fillColor(HEADER_COLOR).set();
    }

    static void money(Worksheet sheet, int row, int column, BigDecimal amount) {
        if (amount != null) {
            sheet.value(row, column, amount);
            sheet.style(row, column).format(MONEY).set();
        }
    }

    static void time(Worksheet sheet, int row, int column, OffsetDateTime time) {
        sheet.value(row, column, time.atZoneSameInstant(ReportPeriod.VIETNAM).toLocalDateTime());
        sheet.style(row, column).format(DATE_TIME).set();
    }

    static void widths(Worksheet sheet, int... widths) {
        for (int column = 0; column < widths.length; column++) {
            sheet.width(column, widths[column]);
        }
    }
}
