package com.dongly.modules.payment.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.payment.dto.PaymentCallbackResponse;
import com.dongly.modules.payment.service.PaymentOrchestratorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Tag(name = "Payment Webhooks & Callbacks", description = "Các endpoint công khai nhận IPN Webhook và Return URL từ các cổng thanh toán")
@RestController
@RequestMapping("/api/v1/payments/callbacks")
public class PaymentCallbackController {

    private final PaymentOrchestratorService paymentOrchestratorService;

    public PaymentCallbackController(PaymentOrchestratorService paymentOrchestratorService) {
        this.paymentOrchestratorService = paymentOrchestratorService;
    }

    /**
     * Endpoint VNPay Return URL (Khách hàng redirect từ cổng VNPay về trình duyệt).
     */
    @Operation(summary = "VNPay Return URL (Redirect từ trình duyệt của khách hàng)")
    @GetMapping("/vnpay")
    public ResponseEntity<ApiResponse<PaymentCallbackResponse>> handleVNPayReturn(
            @RequestParam Map<String, String> allParams,
            HttpServletRequest request
    ) {
        String queryString = request.getQueryString() != null ? request.getQueryString() : "";
        log.info("Nhận VNPay Return callback: {} tham số", allParams.size());

        PaymentCallbackResponse response = paymentOrchestratorService.processGatewayCallback("VNPAY", allParams, queryString);
        return ResponseEntity.ok(ApiResponse.success(response.getMessage(), response));
    }

    /**
     * Endpoint VNPay IPN Webhook (Server-to-Server callback từ máy chủ VNPay).
     * Bắt buộc trả về đúng định dạng JSON chuẩn của VNPay: {"RspCode":"00","Message":"Confirm Success"}.
     */
    @Operation(summary = "VNPay IPN Webhook (Server-to-Server)")
    @RequestMapping(value = "/vnpay-ipn", method = {org.springframework.web.bind.annotation.RequestMethod.GET, org.springframework.web.bind.annotation.RequestMethod.POST})
    public ResponseEntity<Map<String, String>> handleVNPayIpn(
            @RequestParam Map<String, String> allParams,
            HttpServletRequest request
    ) {
        String queryString = request.getQueryString() != null ? request.getQueryString() : "";
        log.info("Nhận VNPay IPN webhook: {} tham số", allParams.size());

        PaymentCallbackResponse response = paymentOrchestratorService.processGatewayCallback("VNPAY", allParams, queryString);

        Map<String, String> vnpayResponse = new HashMap<>();
        if (response.getStatus() == PaymentStatus.PAID) {
            vnpayResponse.put("RspCode", "00");
            vnpayResponse.put("Message", "Confirm Success");
        } else if ("Chữ ký số callback không hợp lệ".equals(response.getMessage())) {
            vnpayResponse.put("RspCode", "97");
            vnpayResponse.put("Message", "Invalid Checksum");
        } else if ("Không tìm thấy giao dịch thanh toán trong hệ thống".equals(response.getMessage())) {
            vnpayResponse.put("RspCode", "01");
            vnpayResponse.put("Message", "Order not found");
        } else if ("Số tiền thanh toán không khớp với hóa đơn".equals(response.getMessage())) {
            vnpayResponse.put("RspCode", "04");
            vnpayResponse.put("Message", "Invalid Amount");
        } else {
            vnpayResponse.put("RspCode", "99");
            vnpayResponse.put("Message", response.getMessage() != null ? response.getMessage() : "Unknown Error");
        }

        return ResponseEntity.ok(vnpayResponse);
    }

    /**
     * Endpoint Mock Webhook (Kiểm thử cổng giả lập).
     */
    @Operation(summary = "Mock Gateway Webhook (Kiểm thử tích hợp)")
    @PostMapping("/mock")
    public ResponseEntity<ApiResponse<PaymentCallbackResponse>> handleMockCallback(
            @RequestParam Map<String, String> params,
            @RequestBody(required = false) String rawBody
    ) {
        log.info("Nhận Mock Webhook callback: {} tham số", params.size());
        String body = rawBody != null ? rawBody : params.toString();
        PaymentCallbackResponse response = paymentOrchestratorService.processGatewayCallback("MOCK", params, body);
        return ResponseEntity.ok(ApiResponse.success(response.getMessage(), response));
    }
}
