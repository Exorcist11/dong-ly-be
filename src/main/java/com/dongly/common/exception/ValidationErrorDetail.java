package com.dongly.common.exception;

import java.util.Locale;

/**
 * Chi tiết lỗi vi phạm tại từng trường dữ liệu khi xác thực (Bean Validation).
 */
public record ValidationErrorDetail(
        String field,
        Object rejectedValue,
        String message
) {
    /** Không trả ngược mật khẩu và token người dùng vừa nhập về phản hồi lỗi. */
    public ValidationErrorDetail {
        String name = field == null ? "" : field.toLowerCase(Locale.ROOT);
        if (name.contains("password") || name.contains("token")) {
            rejectedValue = null;
        }
    }
}
