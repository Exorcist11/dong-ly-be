package com.dongly.modules.payment.adapter.vnpay;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.GatewayQueryResult;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResult;
import com.dongly.modules.payment.port.PaymentGatewayPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Adapter tích hợp cổng thanh toán VNPay theo đặc tả giao thức VNPay 2.1.0.
 * Adapter chỉ giao tiếp và xác thực chữ ký số; KHÔNG can thiệp trực tiếp vào database booking.
 */
@Slf4j
@Component
public class VNPayPaymentGatewayAdapter implements PaymentGatewayPort {

    public static final String PROVIDER_NAME = "VNPAY";
    private static final DateTimeFormatter VNPAY_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PaymentGatewayProperties properties;

    public VNPayPaymentGatewayAdapter(PaymentGatewayProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getProvider() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isEnabled() {
        var config = properties.getGateways().getVnpay();
        // Thiếu khóa bí mật thì không thể xác minh chữ ký callback, coi như cổng đang tắt
        return config.isEnabled()
                && config.getHashSecret() != null && !config.getHashSecret().isBlank()
                && config.getTmnCode() != null && !config.getTmnCode().isBlank();
    }

    @Override
    public PaymentInitResult initiatePayment(PaymentInitCommand command) {
        var vnpayConfig = properties.getGateways().getVnpay();
        if (!vnpayConfig.isEnabled()) {
            throw new AppException(ErrorCode.BUSINESS_RULE_VIOLATION, "Cổng thanh toán VNPay hiện đang tạm bảo trì");
        }

        try {
            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.ofHours(7));
            String createDate = now.format(VNPAY_DATE_FORMATTER);

            OffsetDateTime expireTime = command.getExpiresAt() != null
                    ? command.getExpiresAt().withOffsetSameInstant(ZoneOffset.ofHours(7))
                    : now.plusMinutes(15);
            String expireDate = expireTime.format(VNPAY_DATE_FORMATTER);

            // Số tiền gửi tới VNPay phải nhân 100 theo quy định
            long vnpAmount = command.getAmount().multiply(BigDecimal.valueOf(100)).longValue();

            Map<String, String> vnpParams = new HashMap<>();
            vnpParams.put("vnp_Version", "2.1.0");
            vnpParams.put("vnp_Command", "pay");
            vnpParams.put("vnp_TmnCode", vnpayConfig.getTmnCode());
            vnpParams.put("vnp_Amount", String.valueOf(vnpAmount));
            vnpParams.put("vnp_CurrCode", "VND");
            vnpParams.put("vnp_TxnRef", command.getTransactionCode());
            vnpParams.put("vnp_OrderInfo", command.getOrderInfo() != null ? command.getOrderInfo() : "Thanh toan ve xe Dong Ly: " + command.getTransactionCode());
            vnpParams.put("vnp_OrderType", "other");
            vnpParams.put("vnp_Locale", "vn");
            vnpParams.put("vnp_ReturnUrl", command.getReturnUrl() != null ? command.getReturnUrl() : vnpayConfig.getReturnUrl());
            vnpParams.put("vnp_IpAddr", command.getClientIp() != null ? command.getClientIp() : "127.0.0.1");
            vnpParams.put("vnp_CreateDate", createDate);
            vnpParams.put("vnp_ExpireDate", expireDate);

            StringBuilder query = new StringBuilder();
            String hashData = VNPayUtils.buildHashDataAndQuery(vnpParams, query);
            String secureHash = VNPayUtils.hmacSHA512(vnpayConfig.getHashSecret(), hashData);
            query.append("&vnp_SecureHash=").append(URLEncoder.encode(secureHash, StandardCharsets.US_ASCII));

            String paymentUrl = vnpayConfig.getPaymentUrl() + "?" + query.toString();

            log.info("VNPay tạo payment URL thành công: txnRef={}, amount={}", command.getTransactionCode(), command.getAmount());

            return PaymentInitResult.builder()
                    .success(true)
                    .transactionCode(command.getTransactionCode())
                    .paymentUrl(paymentUrl)
                    .message("Khởi tạo thanh toán VNPay thành công")
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi tạo payment URL VNPay: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể kết nối tới cổng thanh toán VNPay: " + e.getMessage());
        }
    }

    @Override
    public GatewayCallbackResult verifyAndProcessCallback(Map<String, String> params, String rawBody) {
        var vnpayConfig = properties.getGateways().getVnpay();
        String secretKey = vnpayConfig.getHashSecret();

        boolean isValidSignature = VNPayUtils.verifySecureHash(params, secretKey);
        String transactionCode = params.get("vnp_TxnRef");
        String vnpResponseCode = params.get("vnp_ResponseCode");
        String vnpTransactionStatus = params.get("vnp_TransactionStatus");
        String vnpTransactionNo = params.get("vnp_TransactionNo");
        String bankCode = params.get("vnp_BankCode");
        String amountStr = params.get("vnp_Amount");

        BigDecimal amount = BigDecimal.ZERO;
        if (amountStr != null && !amountStr.isBlank()) {
            try {
                // VNPay trả về số tiền nhân 100
                amount = new BigDecimal(amountStr).divide(BigDecimal.valueOf(100));
            } catch (Exception ex) {
                log.warn("Không thể parse số tiền từ callback VNPay: {}", amountStr);
            }
        }

        if (!isValidSignature) {
            log.warn("VNPay callback cảnh báo: Chữ ký số không hợp lệ! txnRef={}", transactionCode);
            return GatewayCallbackResult.builder()
                    .validSignature(false)
                    .success(false)
                    .transactionCode(transactionCode)
                    .gatewayTransactionId(vnpTransactionNo)
                    .amount(amount)
                    .responseCode(vnpResponseCode)
                    .message("Chữ ký số VNPay không hợp lệ (Invalid Checksum)")
                    .rawPayload(rawBody)
                    .build();
        }

        // Response code "00" và Transaction status "00" biểu thị thanh toán thành công
        boolean isSuccess = "00".equals(vnpResponseCode) && ("00".equals(vnpTransactionStatus) || vnpTransactionStatus == null);

        log.info("VNPay callback xác thực thành công: txnRef={}, success={}, responseCode={}",
                transactionCode, isSuccess, vnpResponseCode);

        return GatewayCallbackResult.builder()
                    .validSignature(true)
                    .success(isSuccess)
                    .transactionCode(transactionCode)
                    .gatewayTransactionId(vnpTransactionNo)
                    .amount(amount)
                    .responseCode(vnpResponseCode)
                    .bankCode(bankCode)
                    .message(isSuccess ? "Giao dịch thanh toán VNPay thành công" : "Giao dịch thanh toán VNPay thất bại hoặc bị hủy")
                    .paidAt(OffsetDateTime.now())
                    .rawPayload(rawBody)
                    .build();
    }

    @Override
    public GatewayQueryResult queryTransaction(String transactionCode, String gatewayTxnId) {
        // Trong môi trường sandbox / demo, nếu chưa có kết nối QueryDR VPN/IP Whitelist với VNPay,
        // trả về kết quả an toàn PENDING và log ghi chú
        log.info("VNPay tra cứu giao dịch: txnRef={}, gatewayTxnId={}", transactionCode, gatewayTxnId);
        return GatewayQueryResult.builder()
                .success(true)
                .transactionCode(transactionCode)
                .gatewayTransactionId(gatewayTxnId)
                .status(PaymentStatus.PENDING)
                .message("Trạng thái giao dịch đang chờ xử lý từ phía cổng VNPay")
                .build();
    }
}
