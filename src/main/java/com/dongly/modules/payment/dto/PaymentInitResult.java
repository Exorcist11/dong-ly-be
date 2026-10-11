package com.dongly.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

/**
 * Kết quả chuẩn hóa sau khi cổng thanh toán khởi tạo giao dịch.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentInitResult {
    private boolean success;
    private String transactionCode;
    private String gatewayTransactionId;
    private String paymentUrl;
    private String qrCodeData;
    private String message;
    private Map<String, Object> rawData;
}
