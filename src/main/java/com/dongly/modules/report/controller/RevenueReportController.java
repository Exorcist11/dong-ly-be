package com.dongly.modules.report.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.report.dto.RevenueReportResponse;
import com.dongly.modules.report.service.RevenueReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "Revenue Reports", description = "Báo cáo doanh thu theo dòng tiền thu và hoàn")
@RestController
@RequestMapping("/api/v1/reports/revenue")
@PreAuthorize("hasAuthority('PAYMENT_READ')")
@RequiredArgsConstructor
public class RevenueReportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RevenueReportService reportService;

    @Operation(summary = "Báo cáo doanh thu theo kỳ, tối đa 366 ngày (Yêu cầu quyền PAYMENT_READ)")
    @GetMapping
    public ResponseEntity<ApiResponse<RevenueReportResponse>> getReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success("Lấy báo cáo doanh thu thành công", reportService.getReport(from, to)));
    }

    @Operation(summary = "Tải báo cáo doanh thu dạng Excel (Yêu cầu quyền PAYMENT_READ)")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("doanh-thu_" + from + "_" + to + ".xlsx").build().toString())
                .body(reportService.exportWorkbook(from, to));
    }
}
