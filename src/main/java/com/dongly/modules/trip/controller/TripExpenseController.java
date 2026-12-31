package com.dongly.modules.trip.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.trip.dto.SaveTripExpensesRequest;
import com.dongly.modules.trip.dto.TripExpenseSheetResponse;
import com.dongly.modules.trip.service.TripExpenseService;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Trip Expenses", description = "Chi phí từng chuyến xe")
@RestController
@RequestMapping("/api/v1/trips/{tripId}/expenses")
@RequiredArgsConstructor
public class TripExpenseController {

    private final TripExpenseService expenseService;

    @Operation(summary = "Xem bảng chi phí của chuyến (Yêu cầu quyền TRIP_EXPENSE_READ; doanh thu cần thêm PAYMENT_READ)")
    @GetMapping
    @PreAuthorize("hasAuthority('TRIP_EXPENSE_READ')")
    public ResponseEntity<ApiResponse<TripExpenseSheetResponse>> getSheet(@PathVariable UUID tripId) {
        return ResponseEntity.ok(ApiResponse.success("Lấy chi phí chuyến thành công",
                expenseService.getSheet(tripId, SecurityUtils.getCurrentUser().orElse(null))));
    }

    @Operation(summary = "Lưu toàn bộ bảng chi phí của chuyến (Yêu cầu quyền TRIP_EXPENSE_MANAGE)")
    @PutMapping
    @PreAuthorize("hasAuthority('TRIP_EXPENSE_MANAGE')")
    public ResponseEntity<ApiResponse<TripExpenseSheetResponse>> save(
            @PathVariable UUID tripId, @Valid @RequestBody SaveTripExpensesRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Lưu chi phí chuyến thành công",
                expenseService.save(tripId, request, SecurityUtils.getCurrentUser().orElse(null))));
    }
}
