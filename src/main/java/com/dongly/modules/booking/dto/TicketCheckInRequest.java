package com.dongly.modules.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Yêu cầu soát vé: gửi đúng một trong hai trường qrCode (quét) hoặc ticketCode (nhân viên tự chọn khách)")
public record TicketCheckInRequest(
        @NotNull(message = "Chuyến xe không được để trống")
        UUID tripId,

        @Schema(description = "Nội dung mã QR trên vé, có chữ ký số")
        @Size(max = 2000, message = "Mã QR quá dài")
        String qrCode,

        @Schema(description = "Mã vé", example = "TK-261011-A01-ABCD")
        @Size(max = 50, message = "Mã vé tối đa 50 ký tự")
        String ticketCode
) {
    @AssertTrue(message = "Cần gửi mã QR hoặc mã vé")
    @Schema(hidden = true)
    public boolean isExactlyOneCode() {
        return hasQrCode() != (ticketCode != null && !ticketCode.isBlank());
    }

    public boolean hasQrCode() {
        return qrCode != null && !qrCode.isBlank();
    }
}
