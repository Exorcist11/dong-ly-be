package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.Payment;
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
@Schema(description = "Thông tin thanh toán của đơn đặt vé phục vụ CRM")
public class BookingPaymentInfoResponse {

    @Schema(description = "ID bản ghi thanh toán")
    private UUID id;

    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Mã đơn đặt vé", example = "DL-261011-0001")
    private String bookingCode;

    @Schema(description = "Phương thức thanh toán")
    private PaymentMethod paymentMethod;

    @Schema(description = "Cổng thanh toán (VNPAY, MOCK,...)")
    private String gatewayProvider;

    @Schema(description = "Trạng thái thanh toán")
    private PaymentStatus status;

    @Schema(description = "Số tiền thanh toán")
    private BigDecimal amount;

    @Schema(description = "Mã giao dịch")
    private String transactionCode;

    @Schema(description = "Thời điểm thanh toán thành công")
    private OffsetDateTime paidAt;

    @Schema(description = "Nhân viên xác nhận hoặc cổng thanh toán")
    private String receivedBy;

    @Schema(description = "Ghi chú giao dịch")
    private String note;

    public static BookingPaymentInfoResponse fromEntity(Payment payment) {
        if (payment == null) return null;

        return BookingPaymentInfoResponse.builder()
                .id(payment.getId())
                .bookingId(payment.getBooking() != null ? payment.getBooking().getId() : null)
                .bookingCode(payment.getBooking() != null ? payment.getBooking().getBookingCode() : null)
                .paymentMethod(payment.getPaymentMethod())
                .gatewayProvider(payment.getGatewayProvider())
                .status(payment.getStatus())
                .amount(payment.getAmount())
                .transactionCode(payment.getTransactionCode())
                .paidAt(payment.getPaidAt())
                .receivedBy(payment.getReceivedBy())
                .note(payment.getNote())
                .build();
    }
}
