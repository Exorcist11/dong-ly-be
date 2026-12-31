package com.dongly.modules.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cặp thông tin khách dùng để mở đơn của mình. Gửi trong body để không nằm lại trong log URL.
 */
public record PublicBookingAccessRequest(
        @NotBlank(message = "Mã đơn không được để trống")
        @Size(max = 50, message = "Mã đơn không hợp lệ")
        String bookingCode,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Size(max = 20, message = "Số điện thoại không hợp lệ")
        String phone
) {
}
