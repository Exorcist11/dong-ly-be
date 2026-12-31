package com.dongly.modules.dashboard.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.dashboard.dto.DashboardRange;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse;
import com.dongly.modules.dashboard.service.DashboardService;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Dashboard", description = "Số liệu tổng quan vận hành và bán vé")
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Lấy số liệu tổng quan (Yêu cầu quyền BOOKING_READ; doanh thu cần thêm PAYMENT_READ)")
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('BOOKING_READ')")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getSummary(
            @RequestParam(defaultValue = "TODAY") DashboardRange range
    ) {
        boolean includeRevenue = SecurityUtils.getCurrentUser()
                .map(user -> user.hasPermission("PAYMENT_READ"))
                .orElse(false);
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy số liệu tổng quan thành công", dashboardService.getSummary(range, includeRevenue)));
    }
}
