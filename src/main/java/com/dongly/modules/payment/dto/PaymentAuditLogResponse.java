package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.payment.entity.PaymentAuditLog;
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
@Schema(description = "Thông tin nhật ký kiểm toán giao dịch thanh toán / hoàn tiền")
public class PaymentAuditLogResponse {

    @Schema(description = "ID bản ghi audit")
    private UUID id;

    @Schema(description = "ID giao dịch thanh toán")
    private UUID paymentId;

    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Hành động thực hiện (COUNTER_PAYMENT, VIETQR_CONFIRM, MANUAL_REFUND, ...)")
    private String action;

    @Schema(description = "Trạng thái trước khi thay đổi")
    private PaymentStatus fromStatus;

    @Schema(description = "Trạng thái sau khi thay đổi")
    private PaymentStatus toStatus;

    @Schema(description = "Số tiền liên quan đến hành động (VNĐ)")
    private BigDecimal amount;

    @Schema(description = "Người thực hiện (username nhân viên CRM hoặc SYSTEM)")
    private String performedBy;

    @Schema(description = "Mã tham chiếu giao dịch (biên nhận, mã bank ref, số phiếu chi)")
    private String referenceCode;

    @Schema(description = "Lý do hoặc ghi chú")
    private String reason;

    @Schema(description = "Thời gian ghi nhận")
    private OffsetDateTime createdAt;

    public static PaymentAuditLogResponse fromEntity(PaymentAuditLog entity) {
        if (entity == null) {
            return null;
        }
        return PaymentAuditLogResponse.builder()
                .id(entity.getId())
                .paymentId(entity.getPayment() != null ? entity.getPayment().getId() : null)
                .bookingId(entity.getBooking() != null ? entity.getBooking().getId() : null)
                .action(entity.getAction())
                .fromStatus(entity.getFromStatus())
                .toStatus(entity.getToStatus())
                .amount(entity.getAmount())
                .performedBy(entity.getPerformedBy())
                .referenceCode(entity.getReferenceCode())
                .reason(entity.getReason())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
