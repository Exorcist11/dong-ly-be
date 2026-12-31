package com.dongly.modules.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu giữ ghế của khách đặt trực tuyến (không cần tài khoản).
 */
public record PublicHoldRequest(
        @NotNull(message = "Chuyến xe không được để trống")
        UUID tripId,

        @NotBlank(message = "Họ tên người đặt không được để trống")
        @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
        String customerName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Pattern(regexp = "^0[35789][0-9]{8}$", message = "Số điện thoại không đúng định dạng Việt Nam")
        String customerPhone,

        @NotEmpty(message = "Vui lòng chọn ít nhất một ghế")
        List<@Valid @NotNull Passenger> passengers,

        UUID pickupStopId,

        UUID dropoffStopId,

        @Size(max = 300, message = "Ghi chú tối đa 300 ký tự")
        String note
) {
    public record Passenger(
            @NotNull(message = "Ghế không được để trống")
            UUID seatId,

            @NotBlank(message = "Tên hành khách không được để trống")
            @Size(max = 100, message = "Tên hành khách tối đa 100 ký tự")
            String passengerName
    ) {
    }
}
