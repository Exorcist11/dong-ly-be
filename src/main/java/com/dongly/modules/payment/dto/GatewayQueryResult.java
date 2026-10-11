package com.dongly.modules.payment.dto;

import com.dongly.modules.booking.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Kết quả tra cứu trạng thái giao dịch từ gateway.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayQueryResult {
    private boolean success;
    private String transactionCode;
    private String gatewayTransactionId;
    private PaymentStatus status;
    private BigDecimal amount;
    private String responseCode;
    private String message;
    private OffsetDateTime paidAt;
}
