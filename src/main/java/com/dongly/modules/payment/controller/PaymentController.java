package com.dongly.modules.payment.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.payment.dto.PaymentInitResponse;
import com.dongly.modules.payment.dto.PaymentInitiateRequest;
import com.dongly.modules.payment.dto.PaymentStatusQueryResponse;
import com.dongly.modules.payment.service.PaymentOrchestratorService;
import com.dongly.security.CurrentUser;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Payment Management", description = "Các API khởi tạo thanh toán trực tuyến đa cổng và tra cứu giao dịch")
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentOrchestratorService paymentOrchestratorService;

    public PaymentController(PaymentOrchestratorService paymentOrchestratorService) {
        this.paymentOrchestratorService = paymentOrchestratorService;
    }

    @Operation(summary = "Khởi tạo thanh toán trực tuyến qua cổng (VNPAY, MOCK,...)")
    @PostMapping("/initiate")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE') or hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<PaymentInitResponse>> initiatePayment(
            @Valid @RequestBody PaymentInitiateRequest request
    ) {
        CurrentUser currentUser = SecurityUtils.getCurrentUser().orElse(null);
        PaymentInitResponse response = paymentOrchestratorService.initiateOnlinePayment(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Khởi tạo thanh toán trực tuyến thành công", response));
    }

    @Operation(summary = "Tra cứu và đồng bộ trạng thái giao dịch thanh toán theo Payment ID")
    @GetMapping("/{paymentId}/status")
    @PreAuthorize("hasAuthority('PAYMENT_READ') or hasAuthority('BOOKING_READ')")
    public ResponseEntity<ApiResponse<PaymentStatusQueryResponse>> getPaymentStatus(
            @PathVariable UUID paymentId
    ) {
        PaymentStatusQueryResponse response = paymentOrchestratorService.queryAndSyncPaymentStatus(paymentId);
        return ResponseEntity.ok(ApiResponse.success("Lấy trạng thái thanh toán thành công", response));
    }

    @Operation(summary = "Tra cứu thông tin giao dịch thanh toán theo mã giao dịch nội bộ")
    @GetMapping("/by-transaction/{transactionCode}")
    @PreAuthorize("hasAuthority('PAYMENT_READ') or hasAuthority('BOOKING_READ')")
    public ResponseEntity<ApiResponse<PaymentStatusQueryResponse>> getByTransactionCode(
            @PathVariable String transactionCode
    ) {
        PaymentStatusQueryResponse response = paymentOrchestratorService.getByTransactionCode(transactionCode);
        return ResponseEntity.ok(ApiResponse.success("Lấy thông tin giao dịch thành công", response));
    }
}
