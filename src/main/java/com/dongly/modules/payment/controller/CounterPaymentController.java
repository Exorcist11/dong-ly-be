package com.dongly.modules.payment.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.payment.dto.CounterPaymentRequest;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.dto.PaymentAuditLogResponse;
import com.dongly.modules.payment.dto.VietQrConfirmRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.security.CurrentUser;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Counter Payment & Manual Refund", description = "Các API thu tiền tại quầy, duyệt VietQR tĩnh và ghi nhận hoàn tiền thủ công có kiểm toán")
@RestController
@RequestMapping("/api/v1/payments/counter")
public class CounterPaymentController {

    private final CounterAndRefundPaymentService counterAndRefundPaymentService;

    public CounterPaymentController(CounterAndRefundPaymentService counterAndRefundPaymentService) {
        this.counterAndRefundPaymentService = counterAndRefundPaymentService;
    }

    @Operation(summary = "Thu tiền mặt / POS tại quầy cho đơn giữ chỗ")
    @PostMapping("/pay")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE') or hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> processCounterPayment(
            @Valid @RequestBody CounterPaymentRequest request
    ) {
        CurrentUser currentUser = SecurityUtils.getCurrentUser().orElse(null);
        BookingResponse response = counterAndRefundPaymentService.processCounterPayment(request, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Thu tiền tại quầy thành công, vé điện tử đã được phát hành", response));
    }

    @Operation(summary = "Xác nhận chuyển khoản VietQR Static sau khi đối soát sao kê")
    @PostMapping("/vietqr/confirm")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE') or hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<BookingResponse>> confirmVietQrPayment(
            @Valid @RequestBody VietQrConfirmRequest request
    ) {
        CurrentUser currentUser = SecurityUtils.getCurrentUser().orElse(null);
        BookingResponse response = counterAndRefundPaymentService.confirmVietQrPayment(request, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Xác nhận chuyển khoản VietQR thành công, vé điện tử đã được phát hành", response));
    }

    @Operation(summary = "Ghi nhận hoàn tiền thủ công cho đơn vé đã hủy")
    @PostMapping("/refund")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE') or hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<PaymentAuditLogResponse>> recordManualRefund(
            @Valid @RequestBody ManualRefundRequest request
    ) {
        CurrentUser currentUser = SecurityUtils.getCurrentUser().orElse(null);
        PaymentAuditLogResponse response = counterAndRefundPaymentService.recordManualRefund(request, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Ghi nhận hoàn tiền thủ công thành công", response));
    }

    @Operation(summary = "Lấy lịch sử nhật ký kiểm toán thanh toán & hoàn tiền của một đơn vé")
    @GetMapping("/booking/{bookingId}/audits")
    @PreAuthorize("hasAuthority('PAYMENT_READ') or hasAuthority('PAYMENT_MANAGE') or hasAuthority('BOOKING_READ') or hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<List<PaymentAuditLogResponse>>> getBookingPaymentAudits(
            @PathVariable UUID bookingId
    ) {
        List<PaymentAuditLogResponse> response = counterAndRefundPaymentService.getAuditLogsForBooking(bookingId);
        return ResponseEntity.ok(ApiResponse.success("Lấy nhật ký kiểm toán thanh toán thành công", response));
    }
}
