package com.dongly.modules.report.dto;

import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.TripStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Lãi lỗ theo chuyến, tính theo ngày xe chạy. Doanh thu và lãi là null khi thiếu quyền PAYMENT_READ")
public record TripProfitReportResponse(
        LocalDate from,
        LocalDate to,
        Totals totals,
        @Schema(description = "Số chuyến đã chạy nhưng chưa nhập chi phí: còn những chuyến này thì lãi đang cao hơn thực tế")
        long tripsMissingExpenses,
        List<CategoryTotal> byCategory,
        List<Group> byRoute,
        List<Group> byVehicle,
        List<TripRow> trips
) {
    public record Totals(long trips, long tickets, BigDecimal revenue, BigDecimal expenses, BigDecimal profit) {}

    public record CategoryTotal(ExpenseCategory category, BigDecimal amount) {}

    public record Group(String label, Totals totals) {}

    public record TripRow(
            UUID tripId,
            String tripCode,
            OffsetDateTime departureTime,
            String routeName,
            String plateNumber,
            String driverName,
            TripStatus status,
            long tickets,
            BigDecimal revenue,
            @Schema(description = "Null khi chưa nhập chi phí")
            BigDecimal expenses,
            @Schema(description = "Null khi chưa nhập chi phí")
            BigDecimal profit,
            @Schema(description = "Xe đã xuất bến mà chưa nhập chi phí")
            boolean missingExpenses,
            Map<ExpenseCategory, BigDecimal> byCategory
    ) {}
}
