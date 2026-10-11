package com.dongly.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Kết quả chuẩn hóa sau khi adapter xử lý và xác minh callback/webhook từ gateway.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayCallbackResult {
    private boolean validSignature;
    private boolean success;
    private String transactionCode;
    private String gatewayTransactionId;
    private BigDecimal amount;
    private String responseCode;
    private String message;
    private String bankCode;
    private OffsetDateTime paidAt;
    private String rawPayload;
}
