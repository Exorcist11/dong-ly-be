package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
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
@Schema(description = "Yêu cầu khởi tạo thanh toán trực tuyến qua cổng")
public class PaymentInitiateRequest {

    @NotNull(message = "ID đơn đặt vé không được để trống")
    @Schema(description = "ID đơn đặt vé cần thanh toán", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID bookingId;

    @NotBlank(message = "Cổng thanh toán không được để trống")
    @Schema(description = "Nhà cung cấp cổng thanh toán (VNPAY, MOCK, VIETQR)", example = "VNPAY", requiredMode = Schema.RequiredMode.REQUIRED)
    private String gatewayProvider;

    @Schema(description = "Phương thức thanh toán", example = "ONLINE_GATEWAY")
    @Builder.Default
    private PaymentMethod paymentMethod = PaymentMethod.ONLINE_GATEWAY;

    @Schema(description = "Khóa chống trùng lặp từ phía Client (Idempotency Key)")
    private String idempotencyKey;

    @Schema(description = "Địa chỉ IP của người dùng thực hiện thanh toán", example = "127.0.0.1")
    private String clientIp;

    @Schema(description = "URL redirect trả về trình duyệt sau thanh toán")
    private String returnUrl;

    @Schema(description = "URL redirect khi hủy giao dịch")
    private String cancelUrl;

    @Schema(description = "Ghi chú thanh toán")
    private String note;
}
