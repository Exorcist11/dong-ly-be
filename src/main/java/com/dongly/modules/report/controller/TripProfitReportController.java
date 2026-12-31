package com.dongly.modules.report.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.report.dto.TripProfitReportResponse;
import com.dongly.modules.report.service.TripProfitReportService;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "Trip Profit Reports", description = "Báo cáo chi phí và lãi lỗ theo chuyến")
@RestController
@RequestMapping("/api/v1/reports/trip-profit")
@PreAuthorize("hasAuthority('TRIP_EXPENSE_READ')")
@RequiredArgsConstructor
public class TripProfitReportController {

    private final TripProfitReportService reportService;

    @Operation(summary = "Lãi lỗ từng chuyến theo ngày chạy (Yêu cầu quyền TRIP_EXPENSE_READ; doanh thu và lãi cần thêm PAYMENT_READ)")
    @GetMapping
    public ResponseEntity<ApiResponse<TripProfitReportResponse>> getReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success("Lấy báo cáo lãi lỗ chuyến thành công",
                reportService.getReport(from, to, canSeeRevenue())));
    }

    @Operation(summary = "Tải báo cáo lãi lỗ chuyến dạng Excel (quyền như khi xem)")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ExcelResponse.of("lai-lo-chuyen", from, to, reportService.exportWorkbook(from, to, canSeeRevenue()));
    }

    private static boolean canSeeRevenue() {
        return SecurityUtils.getCurrentUser().map(user -> user.hasPermission("PAYMENT_READ")).orElse(false);
    }
}
