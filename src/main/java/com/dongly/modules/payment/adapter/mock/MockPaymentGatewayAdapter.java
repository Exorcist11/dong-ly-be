package com.dongly.modules.payment.adapter.mock;

import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.GatewayQueryResult;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResult;
import com.dongly.modules.payment.port.PaymentGatewayPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Adapter cổng thanh toán Giả lập (Mock Gateway Adapter) phục vụ kiểm thử đơn vị, kiểm thử tích hợp
 * và kiểm thử luồng tự động không phụ thuộc vào kết nối mạng bên ngoài.
 */
@Slf4j
@Component
public class MockPaymentGatewayAdapter implements PaymentGatewayPort {

    public static final String PROVIDER_NAME = "MOCK";

    private final PaymentGatewayProperties properties;

    public MockPaymentGatewayAdapter(PaymentGatewayProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getProvider() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isEnabled() {
        return properties.getGateways().getMock().isEnabled();
    }

    @Override
    public PaymentInitResult initiatePayment(PaymentInitCommand command) {
        String mockSecret = properties.getGateways().getMock().getSecretKey();
        String baseUrl = properties.getGateways().getMock().getCheckoutBaseUrl();

        String signature = sign(command.getTransactionCode() + "|" + command.getAmount().toPlainString(), mockSecret);
        String mockCheckoutUrl = String.format("%s?txnCode=%s&amount=%s&signature=%s",
                baseUrl,
                command.getTransactionCode(),
                command.getAmount().toPlainString(),
                signature
        );

        String mockQrData = String.format("MOCK_PAY|%s|%s", command.getTransactionCode(), command.getAmount().toPlainString());

        log.info("Mock Gateway khởi tạo thanh toán: txnRef={}, amount={}", command.getTransactionCode(), command.getAmount());

        return PaymentInitResult.builder()
                .success(true)
                .transactionCode(command.getTransactionCode())
                .paymentUrl(mockCheckoutUrl)
                .qrCodeData(mockQrData)
                .message("Khởi tạo thanh toán cổng giả lập thành công")
                .build();
    }

    @Override
    public GatewayCallbackResult verifyAndProcessCallback(Map<String, String> params, String rawBody) {
        String mockSecret = properties.getGateways().getMock().getSecretKey();

        String transactionCode = params.get("txnCode");
        String amountStr = params.get("amount");
        String status = params.get("status"); // "SUCCESS", "FAILED"
        String signature = params.get("signature");

        BigDecimal amount = amountStr != null ? new BigDecimal(amountStr) : BigDecimal.ZERO;
        String expectedSignature = sign(transactionCode + "|" + amount.toPlainString(), mockSecret);

        boolean isValidSignature = expectedSignature.equals(signature);

        if (!isValidSignature) {
            log.warn("Mock Gateway callback chữ ký không hợp lệ: txnCode={}", transactionCode);
            return GatewayCallbackResult.builder()
                    .validSignature(false)
                    .success(false)
                    .transactionCode(transactionCode)
                    .amount(amount)
                    .message("Chữ ký số cổng giả lập không hợp lệ")
                    .rawPayload(rawBody)
                    .build();
        }

        boolean isSuccess = "SUCCESS".equalsIgnoreCase(status);
        String gatewayTxnId = params.getOrDefault("gatewayTxnId", "MOCK-TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        return GatewayCallbackResult.builder()
                .validSignature(true)
                .success(isSuccess)
                .transactionCode(transactionCode)
                .gatewayTransactionId(gatewayTxnId)
                .amount(amount)
                .responseCode(isSuccess ? "00" : "99")
                .bankCode("MOCK_BANK")
                .message(isSuccess ? "Thanh toán giả lập thành công" : "Thanh toán giả lập thất bại")
                .paidAt(OffsetDateTime.now())
                .rawPayload(rawBody)
                .build();
    }

    @Override
    public GatewayQueryResult queryTransaction(String transactionCode, String gatewayTxnId) {
        return GatewayQueryResult.builder()
                .success(true)
                .transactionCode(transactionCode)
                .gatewayTransactionId(gatewayTxnId)
                .status(PaymentStatus.PAID)
                .message("Giao dịch giả lập đã thanh toán thành công")
                .build();
    }

    private String sign(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(secretKey);
            byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
