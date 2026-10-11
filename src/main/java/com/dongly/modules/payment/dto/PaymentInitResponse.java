package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Thông tin kết quả sau khi khởi tạo thanh toán trực tuyến")
public class PaymentInitResponse {

    @Schema(description = "ID bản ghi thanh toán")
    private UUID paymentId;

    @Schema(description = "Mã giao dịch nội bộ duy nhất")
    private String transactionCode;

    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Mã đơn đặt vé")
    private String bookingCode;

    @Schema(description = "Số tiền cần thanh toán (VNĐ)")
    private BigDecimal amount;

    @Schema(description = "Nhà cung cấp cổng thanh toán")
    private String gatewayProvider;

    @Schema(description = "Trạng thái giao dịch")
    private PaymentStatus status;

    @Schema(description = "Đường link dẫn tới trang thanh toán của cổng")
    private String paymentUrl;

    @Schema(description = "Mã QR dữ liệu thanh toán (nếu cổng hỗ trợ)")
    private String qrCodeData;

    @Schema(description = "Thời hạn hết hiệu lực của giao dịch thanh toán")
    private OffsetDateTime expiredAt;

    @Schema(description = "Thời điểm khởi tạo")
    private OffsetDateTime createdAt;
}
