package com.dongly.modules.payment.port;

import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.GatewayQueryResult;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResult;

import java.util.Map;

/**
 * Cổng giao tiếp chung (SPI Port) cho các Adapter cổng thanh toán.
 * Mỗi Adapter chỉ chịu trách nhiệm giao tiếp, ký/xác thực chữ ký và chuẩn hóa dữ liệu với cổng tương ứng.
 * Adapter KHÔNG được phép truy cập database để thay đổi booking hoặc phát hành vé.
 */
public interface PaymentGatewayPort {

    /**
     * Tên định danh nhà cung cấp cổng thanh toán (ví dụ: VNPAY, MOCK, VIETQR, MOMO).
     */
    String getProvider();

    /**
     * Cổng có đang được bật và cấu hình đầy đủ hay không. Cổng tắt sẽ bị từ chối ở cả khởi tạo lẫn callback.
     */
    boolean isEnabled();

    /**
     * Khởi tạo giao dịch thanh toán và sinh URL hoặc QR thanh toán.
     */
    PaymentInitResult initiatePayment(PaymentInitCommand command);

    /**
     * Xác minh chữ ký số và xử lý callback/webhook/IPN từ gateway.
     */
    GatewayCallbackResult verifyAndProcessCallback(Map<String, String> params, String rawBody);

    /**
     * Tra cứu trạng thái giao dịch trực tiếp từ gateway (QueryDR / polling).
     */
    GatewayQueryResult queryTransaction(String transactionCode, String gatewayTxnId);

    /**
     * Kiểm tra xem adapter có hỗ trợ provider này không.
     */
    default boolean supports(String provider) {
        return provider != null && getProvider().equalsIgnoreCase(provider.trim());
    }
}
