package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Kết quả xử lý callback thanh toán")
public class PaymentCallbackResponse {

    @Schema(description = "Mã giao dịch nội bộ")
    private String transactionCode;

    @Schema(description = "Mã đơn đặt vé")
    private String bookingCode;

    @Schema(description = "Trạng thái thanh toán")
    private PaymentStatus status;

    @Schema(description = "Mã giao dịch từ cổng")
    private String gatewayTransactionId;

    @Schema(description = "Thông điệp kết quả")
    private String message;
}
