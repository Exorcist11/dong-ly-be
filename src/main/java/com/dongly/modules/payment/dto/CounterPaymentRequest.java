package com.dongly.modules.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Yêu cầu ghi nhận thu tiền tại quầy (tiền mặt / chuyển khoản thủ công)")
public class CounterPaymentRequest {

    @NotNull(message = "ID đơn đặt vé không được để trống")
    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Mã tham chiếu biên nhận / mã phiếu thu", example = "PT-20261011-001")
    private String receiptNumber;

    @Schema(description = "Ghi chú giao dịch thu tiền tại quầy")
    private String note;
}
