package com.dongly.modules.payment;

import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.payment.adapter.mock.MockPaymentGatewayAdapter;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MockPaymentGatewayAdapterTest {

    private MockPaymentGatewayAdapter adapter;
    private PaymentGatewayProperties properties;
    private String testMockSecret = "TEST_MOCK_SECRET_KEY_123456";

    @BeforeEach
    void setUp() {
        properties = new PaymentGatewayProperties();
        properties.getGateways().getMock().setEnabled(true);
        properties.getGateways().getMock().setSecretKey(testMockSecret);
        properties.getGateways().getMock().setCheckoutBaseUrl("http://localhost:8080/checkout");

        adapter = new MockPaymentGatewayAdapter(properties);
    }

    @Test
    @DisplayName("Mock adapter sinh paymentUrl và qrCodeData hợp lệ")
    void initiatePayment_ValidCommand_ReturnsMockUrl() {
        PaymentInitCommand command = PaymentInitCommand.builder()
                .transactionCode("PAY-MOCK-001")
                .bookingId(UUID.randomUUID())
                .amount(new BigDecimal("150000.00"))
                .expiresAt(OffsetDateTime.now().plusMinutes(15))
                .build();

        PaymentInitResult result = adapter.initiatePayment(command);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTransactionCode()).isEqualTo("PAY-MOCK-001");
        assertThat(result.getPaymentUrl()).contains("http://localhost:8080/checkout?txnCode=PAY-MOCK-001");
        assertThat(result.getQrCodeData()).contains("MOCK_PAY|PAY-MOCK-001|150000.00");
    }

    @Test
    @DisplayName("Mock adapter xác minh chữ ký callback thành công")
    void verifyCallback_ValidSignature_ReturnsSuccess() throws Exception {
        String txnCode = "PAY-MOCK-001";
        String amount = "150000.00";
        String signature = sign(txnCode + "|" + amount, testMockSecret);

        Map<String, String> params = new HashMap<>();
        params.put("txnCode", txnCode);
        params.put("amount", amount);
        params.put("status", "SUCCESS");
        params.put("signature", signature);

        GatewayCallbackResult result = adapter.verifyAndProcessCallback(params, params.toString());

        assertThat(result.isValidSignature()).isTrue();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTransactionCode()).isEqualTo(txnCode);
        assertThat(result.getAmount()).isEqualByComparingTo("150000.00");
    }

    @Test
    @DisplayName("Mock adapter từ chối callback khi chữ ký sai")
    void verifyCallback_InvalidSignature_ReturnsInvalidSignature() {
        Map<String, String> params = new HashMap<>();
        params.put("txnCode", "PAY-MOCK-001");
        params.put("amount", "150000.00");
        params.put("status", "SUCCESS");
        params.put("signature", "INVALID_SIG");

        GatewayCallbackResult result = adapter.verifyAndProcessCallback(params, "raw");

        assertThat(result.isValidSignature()).isFalse();
        assertThat(result.isSuccess()).isFalse();
    }

    private String sign(String data, String key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(secretKey);
        byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
