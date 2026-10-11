package com.dongly.modules.payment;

import com.dongly.modules.payment.adapter.vnpay.VNPayPaymentGatewayAdapter;
import com.dongly.modules.payment.adapter.vnpay.VNPayUtils;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VNPayPaymentGatewayAdapterTest {

    private VNPayPaymentGatewayAdapter adapter;
    private PaymentGatewayProperties properties;
    private String testSecretKey = "TEST_HASH_SECRET_KEY_FOR_UNIT_TEST_1234567890";

    @BeforeEach
    void setUp() {
        properties = new PaymentGatewayProperties();
        var vnpayProps = properties.getGateways().getVnpay();
        vnpayProps.setEnabled(true);
        vnpayProps.setTmnCode("TEST_TMN_CODE");
        vnpayProps.setHashSecret(testSecretKey);
        vnpayProps.setPaymentUrl("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
        vnpayProps.setReturnUrl("http://localhost:4200/payment/vnpay-return");

        adapter = new VNPayPaymentGatewayAdapter(properties);
    }

    @Test
    @DisplayName("Khởi tạo thanh toán VNPay sinh paymentUrl hợp lệ kèm mã băm HMAC-SHA512")
    void initiatePayment_ValidCommand_ReturnsPaymentUrlWithSecureHash() {
        PaymentInitCommand command = PaymentInitCommand.builder()
                .transactionCode("PAY-TEST-001")
                .bookingId(UUID.randomUUID())
                .bookingCode("DL-261011-0001")
                .amount(new BigDecimal("250000.00"))
                .orderInfo("Thanh toan ve xe Dong Ly")
                .clientIp("127.0.0.1")
                .returnUrl("http://localhost:4200/return")
                .expiresAt(OffsetDateTime.now().plusMinutes(15))
                .build();

        PaymentInitResult result = adapter.initiatePayment(command);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTransactionCode()).isEqualTo("PAY-TEST-001");
        assertThat(result.getPaymentUrl()).contains("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
        assertThat(result.getPaymentUrl()).contains("vnp_TmnCode=TEST_TMN_CODE");
        assertThat(result.getPaymentUrl()).contains("vnp_Amount=25000000"); // 250000 * 100
        assertThat(result.getPaymentUrl()).contains("vnp_TxnRef=PAY-TEST-001");
        assertThat(result.getPaymentUrl()).contains("vnp_SecureHash=");
    }

    @Test
    @DisplayName("Xác thực callback VNPay thành công khi chữ ký số và response code 00 hợp lệ")
    void verifyCallback_ValidSignatureAndSuccessCode_ReturnsSuccess() {
        Map<String, String> params = new HashMap<>();
        params.put("vnp_TmnCode", "TEST_TMN_CODE");
        params.put("vnp_Amount", "25000000"); // 250000 đ
        params.put("vnp_TxnRef", "PAY-TEST-001");
        params.put("vnp_OrderInfo", "Thanh toan don ve");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "14892011");
        params.put("vnp_BankCode", "NCB");
        params.put("vnp_PayDate", "20261011190000");

        // Tính chữ ký số chuẩn
        StringBuilder query = new StringBuilder();
        String hashData = VNPayUtils.buildHashDataAndQuery(params, query);
        String secureHash = VNPayUtils.hmacSHA512(testSecretKey, hashData);
        params.put("vnp_SecureHash", secureHash);

        GatewayCallbackResult result = adapter.verifyAndProcessCallback(params, query.toString());

        assertThat(result.isValidSignature()).isTrue();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTransactionCode()).isEqualTo("PAY-TEST-001");
        assertThat(result.getAmount()).isEqualByComparingTo("250000.00");
        assertThat(result.getGatewayTransactionId()).isEqualTo("14892011");
        assertThat(result.getResponseCode()).isEqualTo("00");
    }

    @Test
    @DisplayName("Từ chối callback VNPay khi chữ ký số bị giả mạo hoặc sai lệch")
    void verifyCallback_TamperedSignature_ReturnsInvalidSignature() {
        Map<String, String> params = new HashMap<>();
        params.put("vnp_TmnCode", "TEST_TMN_CODE");
        params.put("vnp_Amount", "25000000");
        params.put("vnp_TxnRef", "PAY-TEST-001");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_SecureHash", "FAKE_INVALID_SIGNATURE_HASH_VALUE_HERE");

        GatewayCallbackResult result = adapter.verifyAndProcessCallback(params, "raw_params");

        assertThat(result.isValidSignature()).isFalse();
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Chữ ký số VNPay không hợp lệ");
    }

    @Test
    @DisplayName("Xử lý callback VNPay khi chữ ký đúng nhưng khách hàng hủy giao dịch (code 24)")
    void verifyCallback_ValidSignatureUserCancelled_ReturnsFailed() {
        Map<String, String> params = new HashMap<>();
        params.put("vnp_TmnCode", "TEST_TMN_CODE");
        params.put("vnp_Amount", "25000000");
        params.put("vnp_TxnRef", "PAY-TEST-001");
        params.put("vnp_ResponseCode", "24"); // Khách hàng hủy giao dịch
        params.put("vnp_TransactionStatus", "02");

        StringBuilder query = new StringBuilder();
        String hashData = VNPayUtils.buildHashDataAndQuery(params, query);
        String secureHash = VNPayUtils.hmacSHA512(testSecretKey, hashData);
        params.put("vnp_SecureHash", secureHash);

        GatewayCallbackResult result = adapter.verifyAndProcessCallback(params, query.toString());

        assertThat(result.isValidSignature()).isTrue();
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getResponseCode()).isEqualTo("24");
    }
}
