package com.dongly.modules.dashboard.dto;

import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.fleet.entity.VehicleType;
import com.dongly.modules.trip.entity.TripStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "Số liệu tổng quan vận hành. Trường doanh thu là null khi người gọi không có quyền PAYMENT_READ")
public record DashboardSummaryResponse(
        DashboardRange range,
        LocalDate fromDate,
        LocalDate toDate,
        Metric ticketsSold,
        Metric revenue,
        Metric trips,
        Metric newCustomers,
        @Schema(description = "Số chuyến đang chạy trên đường tại thời điểm truy vấn")
        long runningTrips,
        @Schema(description = "Số liệu theo ngày, tối thiểu 7 ngày gần nhất")
        List<DailyPoint> daily,
        Occupancy occupancy,
        List<TripItem> todayTrips,
        List<ActivityItem> recentActivities,
        OffsetDateTime generatedAt
) {

    @Schema(description = "Giá trị kỳ này và kỳ liền trước có cùng độ dài")
    public record Metric(BigDecimal current, BigDecimal previous) {}

    public record DailyPoint(LocalDate date, long ticketsSold, BigDecimal revenue, long trips) {}

    public record Occupancy(long totalSeats, long soldSeats, List<VehicleTypeSeats> soldByVehicleType) {}

    public record VehicleTypeSeats(VehicleType vehicleType, long soldSeats) {}

    public record TripItem(
            UUID id,
            String code,
            OffsetDateTime departureTime,
            String routeName,
            String plateNumber,
            VehicleType vehicleType,
            long soldSeats,
            int totalSeats,
            TripStatus status,
            @Schema(description = "Đã quá giờ khởi hành nhưng chưa xuất bến")
            boolean delayed
    ) {}

    public record ActivityItem(
            UUID bookingId,
            String bookingCode,
            BookingStatus status,
            String customerName,
            String routeName,
            OffsetDateTime occurredAt
    ) {}
}
