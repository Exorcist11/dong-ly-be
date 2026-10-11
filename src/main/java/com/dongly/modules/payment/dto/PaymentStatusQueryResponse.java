package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentMethod;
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
@Schema(description = "Thông tin chi tiết trạng thái thanh toán phục vụ đối soát và tra cứu")
public class PaymentStatusQueryResponse {

    @Schema(description = "ID giao dịch thanh toán")
    private UUID paymentId;

    @Schema(description = "Mã giao dịch nội bộ")
    private String transactionCode;

    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Mã đơn đặt vé")
    private String bookingCode;

    @Schema(description = "Phương thức thanh toán")
    private PaymentMethod paymentMethod;

    @Schema(description = "Nhà cung cấp cổng thanh toán")
    private String gatewayProvider;

    @Schema(description = "Mã giao dịch từ phía cổng thanh toán")
    private String gatewayTransactionId;

    @Schema(description = "Trạng thái thanh toán hiện tại")
    private PaymentStatus status;

    @Schema(description = "Số tiền thanh toán")
    private BigDecimal amount;

    @Schema(description = "Thời điểm thanh toán thành công")
    private OffsetDateTime paidAt;

    @Schema(description = "Lý do thất bại nếu có")
    private String failureReason;

    @Schema(description = "Thời hạn hết hiệu lực của link thanh toán")
    private OffsetDateTime expiredAt;
}
