package com.dongly.modules.report.service;

import com.dongly.modules.report.dto.TripProfitReportResponse;
import com.dongly.modules.report.dto.TripProfitReportResponse.Group;
import com.dongly.modules.report.dto.TripProfitReportResponse.TripRow;
import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.TripStatus;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Ghi báo cáo lãi lỗ chuyến ra Excel. Không có quyền xem doanh thu thì file không có cột doanh thu và lãi. */
@Component
public class TripProfitWorkbookWriter {

    private static final ExpenseCategory[] CATEGORIES = ExpenseCategory.values();

    public byte[] write(TripProfitReportResponse report, boolean includeRevenue) {
        return ExcelSheets.build(workbook -> {
            writeSummary(workbook.newWorksheet("Tổng hợp"), report, includeRevenue);
            writeTrips(workbook.newWorksheet("Từng chuyến"), report, includeRevenue);
        });
    }

    private void writeSummary(Worksheet sheet, TripProfitReportResponse report, boolean includeRevenue) {
        ExcelSheets.widths(sheet, 38, 12, 10, 18, 18, 18);
        ExcelSheets.title(sheet,
                includeRevenue ? "LÃI LỖ THEO CHUYẾN - NHÀ XE ĐÔNG LÝ" : "CHI PHÍ THEO CHUYẾN - NHÀ XE ĐÔNG LÝ",
                ReportPeriod.describe(report.from(), report.to()),
                "Tính theo ngày xe chạy. Đơn vị: đồng",
                report.tripsMissingExpenses() == 0 ? "" : "Lưu ý: " + report.tripsMissingExpenses()
                        + " chuyến đã chạy chưa nhập chi phí, tổng chi phí còn thiếu");

        int row = table(sheet, 5, "Tổng cộng", List.of(new Group("Toàn kỳ", report.totals())), includeRevenue);
        row = table(sheet, row, "Theo tuyến", report.byRoute(), includeRevenue);
        row = table(sheet, row, "Theo xe", report.byVehicle(), includeRevenue);
        ExcelSheets.header(sheet, row, "Theo loại chi phí", "Số tiền");
        for (var item : report.byCategory()) {
            sheet.value(++row, 0, item.category().getLabel());
            ExcelSheets.money(sheet, row, 1, item.amount());
        }
    }

    private int table(Worksheet sheet, int start, String title, List<Group> groups, boolean includeRevenue) {
        if (includeRevenue) {
            ExcelSheets.header(sheet, start, title, "Số chuyến", "Số vé", "Chi phí", "Doanh thu", "Lãi");
        } else {
            ExcelSheets.header(sheet, start, title, "Số chuyến", "Số vé", "Chi phí");
        }
        int row = start + 1;
        for (Group group : groups) {
            sheet.value(row, 0, group.label());
            sheet.value(row, 1, group.totals().trips());
            sheet.value(row, 2, group.totals().tickets());
            ExcelSheets.money(sheet, row, 3, group.totals().expenses());
            ExcelSheets.money(sheet, row, 4, group.totals().revenue());
            ExcelSheets.money(sheet, row++, 5, group.totals().profit());
        }
        return row + 1;
    }

    private void writeTrips(Worksheet sheet, TripProfitReportResponse report, boolean includeRevenue) {
        List<String> names = new ArrayList<>(List.of("Giờ chạy", "Mã chuyến", "Tuyến", "Xe", "Tài xế", "Trạng thái", "Số vé"));
        for (ExpenseCategory category : CATEGORIES) {
            names.add(category.getLabel());
        }
        names.add("Tổng chi phí");
        if (includeRevenue) {
            names.add("Doanh thu");
            names.add("Lãi");
        }
        ExcelSheets.widths(sheet, 18, 28, 28, 14, 22, 14, 8, 14, 14, 14, 14, 14, 14, 14, 14, 16, 16, 16);
        ExcelSheets.header(sheet, 0, names.toArray(String[]::new));

        int row = 1;
        for (TripRow trip : report.trips()) {
            ExcelSheets.time(sheet, row, 0, trip.departureTime());
            sheet.value(row, 1, trip.tripCode());
            sheet.value(row, 2, trip.routeName());
            sheet.value(row, 3, trip.plateNumber());
            sheet.value(row, 4, trip.driverName());
            sheet.value(row, 5, statusLabel(trip.status()));
            sheet.value(row, 6, trip.tickets());
            int column = 7;
            for (ExpenseCategory category : CATEGORIES) {
                ExcelSheets.money(sheet, row, column++, trip.byCategory().get(category));
            }
            if (trip.expenses() == null) {
                sheet.value(row, column, "Chưa nhập");
            }
            ExcelSheets.money(sheet, row, column++, trip.expenses());
            ExcelSheets.money(sheet, row, column++, trip.revenue());
            ExcelSheets.money(sheet, row, column, trip.profit());
            row++;
        }
        sheet.freezePane(2, 1);
        sheet.setAutoFilter(0, 0, Math.max(row - 1, 0), names.size() - 1);
    }

    private static String statusLabel(TripStatus status) {
        return switch (status) {
            case SCHEDULED -> "Đã lên lịch";
            case READY -> "Sẵn sàng";
            case DEPARTED -> "Đang chạy";
            case COMPLETED -> "Hoàn thành";
            case CANCELLED -> "Đã hủy";
        };
    }
}
