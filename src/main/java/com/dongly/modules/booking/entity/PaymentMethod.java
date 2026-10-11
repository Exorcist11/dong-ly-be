package com.dongly.modules.booking.entity;

/**
 * Phương thức thanh toán được hỗ trợ trong hệ thống.
 */
public enum PaymentMethod {
    CASH,           // Tiền mặt tại quầy
    BANK_TRANSFER,  // Chuyển khoản ngân hàng thủ công
    VIETQR,         // Quét mã VietQR
    ONLINE_GATEWAY, // Cổng thanh toán trực tuyến chung
    VNPAY,          // Cổng thanh toán VNPay
    MOCK            // Cổng thanh toán giả lập kiểm thử
}
