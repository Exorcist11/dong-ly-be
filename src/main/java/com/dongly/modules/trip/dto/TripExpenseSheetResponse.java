package com.dongly.modules.trip.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "Bảng chi phí của một chuyến")
public record TripExpenseSheetResponse(
        UUID tripId,
        String tripCode,
        String routeName,
        OffsetDateTime departureTime,
        List<ExpenseLine> expenses,
        BigDecimal totalExpenses,
        @Schema(description = "Tiền vé thực thu (đã trừ hoàn). Null khi thiếu quyền PAYMENT_READ")
        BigDecimal revenue,
        String revision,
        String updatedBy,
        OffsetDateTime updatedAt,
        @Schema(description = "Chuyến cùng tuyến gần nhất đã nhập chi phí, để điền nhanh. Null khi chưa có")
        Previous previous
) {
    public record Previous(String tripCode, OffsetDateTime departureTime, List<ExpenseLine> expenses) {}
}
