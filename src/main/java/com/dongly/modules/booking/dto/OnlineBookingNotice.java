package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "Đơn khách vừa tự đặt trên web, dùng cho chuông thông báo của nhân viên")
public record OnlineBookingNotice(
        UUID bookingId,
        String bookingCode,
        BookingStatus status,
        String customerName,
        String customerPhone,
        String routeName,
        OffsetDateTime departureTime,
        List<String> seatCodes,
        BigDecimal totalAmount,
        OffsetDateTime holdExpiresAt,
        OffsetDateTime createdAt
) {
    public static OnlineBookingNotice from(Booking booking, List<String> seatCodes) {
        return new OnlineBookingNotice(
                booking.getId(),
                booking.getBookingCode(),
                booking.getStatus(),
                booking.getCustomer().getFullName(),
                booking.getCustomer().getPhone(),
                booking.getTrip().getRoute().getName(),
                booking.getTrip().getDepartureTime(),
                seatCodes,
                booking.getTotalAmount(),
                booking.getHoldExpiresAt(),
                booking.getCreatedAt());
    }
}
