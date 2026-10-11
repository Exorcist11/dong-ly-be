package com.dongly.modules.booking.entity;

/**
 * Trạng thái giao dịch thanh toán trong hệ thống.
 */
public enum PaymentStatus {
    /** Đang chờ khách hàng thanh toán tại cổng / chờ IPN callback */
    PENDING,

    /** Đã thanh toán thành công */
    PAID,

    /** Thanh toán thất bại hoặc bị cổng từ chối */
    FAILED,

    /** Quá hạn chờ thanh toán */
    EXPIRED,

    /** Giao dịch bị hủy chủ động */
    CANCELLED,

    /** Đã hoàn tiền cho khách (thủ công) */
    REFUNDED
}
