package com.dongly.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lệnh chuẩn hóa gửi tới adapter cổng thanh toán để khởi tạo giao dịch.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentInitCommand {
    private String transactionCode;
    private UUID bookingId;
    private String bookingCode;
    private BigDecimal amount;
    private String orderInfo;
    private String clientIp;
    private String returnUrl;
    private String cancelUrl;
    private OffsetDateTime expiresAt;
}
