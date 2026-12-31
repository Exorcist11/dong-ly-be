package com.dongly.modules.report.service;

import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.report.dto.RevenueEntry;
import com.dongly.modules.report.dto.RevenueReportResponse;
import com.dongly.modules.report.dto.RevenueReportResponse.Row;
import com.dongly.modules.report.dto.RevenueReportResponse.Totals;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Function;

/** Ghi báo cáo doanh thu ra file Excel. Chữ luôn ghi dạng văn bản nên tên khách không thể thành công thức. */
@Component
public class RevenueWorkbookWriter {

    private static final String MONEY = "#,##0";
    private static final String DATE = "dd/mm/yyyy";
    private static final String DATE_TIME = "dd/mm/yyyy hh:mm";
    private static final String HEADER_COLOR = "E1141C";

    public byte[] write(RevenueReportResponse report, List<RevenueEntry> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook workbook = new Workbook(out, "Dong Ly", "1.0")) {
            writeSummary(workbook.newWorksheet("Tổng hợp"), report);
            writeDaily(workbook.newWorksheet("Theo ngày"), report);
            writeEntries(workbook.newWorksheet("Giao dịch"), entries);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private void writeSummary(Worksheet sheet, RevenueReportResponse report) {
        widths(sheet, 38, 14, 10, 18, 18, 18);
        sheet.value(0, 0, "BÁO CÁO DOANH THU - NHÀ XE ĐÔNG LÝ");
        sheet.style(0, 0).bold().fontSize(14).set();
        sheet.value(1, 0, "Từ " + report.from().format(RevenueReportService.DAY)
                + " đến " + report.to().format(RevenueReportService.DAY));
        sheet.value(2, 0, "Tiền thu tính theo ngày thu, tiền hoàn trừ vào ngày hoàn. Đơn vị: đồng");

        int row = table(sheet, 4, "Tổng cộng", List.of(new Row("Toàn kỳ", report.totals())), Function.identity());
        row = table(sheet, row, "Theo tuyến", report.byRoute(), Function.identity());
        row = table(sheet, row, "Theo hình thức thanh toán", report.byMethod(),
                key -> methodLabel(PaymentMethod.valueOf(key)));
        row = table(sheet, row, "Theo kênh bán", report.byChannel(), key -> channelLabel(BookingChannel.valueOf(key)));
        table(sheet, row, "Theo nhân viên thu, hoàn tiền", report.byStaff(),
                key -> "SYSTEM".equals(key) ? "Tự động" : key);
    }

    private int table(Worksheet sheet, int start, String title, List<Row> rows, Function<String, String> label) {
        header(sheet, start, title, "Số lần thu", "Số vé", "Đã thu", "Đã hoàn", "Thực thu");
        int row = start + 1;
        for (Row item : rows) {
            sheet.value(row, 0, label.apply(item.label()));
            totals(sheet, row++, item.totals());
        }
        if (rows.isEmpty()) {
            sheet.value(row++, 0, "Không có giao dịch");
        }
        return row + 1;
    }

    private void writeDaily(Worksheet sheet, RevenueReportResponse report) {
        widths(sheet, 14, 14, 10, 18, 18, 18);
        header(sheet, 0, "Ngày", "Số lần thu", "Số vé", "Đã thu", "Đã hoàn", "Thực thu");
        int row = 1;
        for (Row day : report.daily()) {
            sheet.value(row, 0, LocalDate.parse(day.label()));
            sheet.style(row, 0).format(DATE).set();
            totals(sheet, row++, day.totals());
        }
        sheet.value(row, 0, "Tổng");
        totals(sheet, row, report.totals());
        sheet.range(row, 0, row, 5).style().bold().set();
        sheet.freezePane(0, 1);
    }

    private void writeEntries(Worksheet sheet, List<RevenueEntry> entries) {
        widths(sheet, 18, 10, 18, 26, 14, 28, 18, 20, 22, 28, 16, 8, 16);
        header(sheet, 0, "Thời gian", "Loại", "Mã đơn", "Khách hàng", "Điện thoại", "Tuyến", "Giờ chạy", "Kênh bán",
                "Hình thức", "Mã giao dịch", "Nhân viên", "Số vé", "Số tiền");
        int row = 1;
        for (RevenueEntry e : entries) {
            time(sheet, row, 0, e.time());
            sheet.value(row, 1, e.refund() ? "Hoàn" : "Thu");
            sheet.value(row, 2, e.bookingCode());
            sheet.value(row, 3, e.customerName());
            sheet.value(row, 4, e.customerPhone());
            sheet.value(row, 5, e.routeName());
            time(sheet, row, 6, e.departureTime());
            sheet.value(row, 7, channelLabel(e.channel()));
            sheet.value(row, 8, methodLabel(e.method()));
            sheet.value(row, 9, e.reference());
            sheet.value(row, 10, e.staff());
            sheet.value(row, 11, e.tickets());
            sheet.value(row, 12, e.refund() ? e.amount().negate() : e.amount());
            sheet.style(row, 12).format(MONEY).set();
            row++;
        }
        sheet.freezePane(0, 1);
        sheet.setAutoFilter(0, 0, Math.max(row - 1, 0), 12);
    }

    private void totals(Worksheet sheet, int row, Totals totals) {
        sheet.value(row, 1, totals.payments());
        sheet.value(row, 2, totals.tickets());
        sheet.value(row, 3, totals.collected());
        sheet.value(row, 4, totals.refunded());
        sheet.value(row, 5, totals.net());
        sheet.range(row, 3, row, 5).style().format(MONEY).set();
    }

    private void header(Worksheet sheet, int row, String... names) {
        for (int column = 0; column < names.length; column++) {
            sheet.value(row, column, names[column]);
        }
        sheet.range(row, 0, row, names.length - 1).style().bold().fontColor("FFFFFF").fillColor(HEADER_COLOR).set();
    }

    private void time(Worksheet sheet, int row, int column, OffsetDateTime time) {
        sheet.value(row, column, time.atZoneSameInstant(RevenueReportService.VIETNAM).toLocalDateTime());
        sheet.style(row, column).format(DATE_TIME).set();
    }

    private void widths(Worksheet sheet, int... widths) {
        for (int column = 0; column < widths.length; column++) {
            sheet.width(column, widths[column]);
        }
    }

    private static String methodLabel(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Tiền mặt";
            case BANK_TRANSFER -> "Chuyển khoản";
            case VIETQR -> "VietQR";
            case VNPAY -> "VNPay";
            case ONLINE_GATEWAY -> "Cổng trực tuyến";
            case MOCK -> "Giả lập (thử nghiệm)";
        };
    }

    private static String channelLabel(BookingChannel channel) {
        return switch (channel) {
            case CRM_PHONE -> "Tại quầy, điện thoại";
            case CRM_POS -> "Tại bến";
            case ONLINE -> "Khách đặt trên web";
        };
    }
}
