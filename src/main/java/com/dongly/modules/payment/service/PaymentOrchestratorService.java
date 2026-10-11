package com.dongly.modules.payment.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.common.exception.ResourceNotFoundException;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.booking.service.TicketIssuanceService;
import com.dongly.modules.payment.dto.GatewayCallbackResult;
import com.dongly.modules.payment.dto.GatewayQueryResult;
import com.dongly.modules.payment.dto.PaymentCallbackResponse;
import com.dongly.modules.payment.dto.PaymentInitCommand;
import com.dongly.modules.payment.dto.PaymentInitResponse;
import com.dongly.modules.payment.dto.PaymentInitResult;
import com.dongly.modules.payment.dto.PaymentInitiateRequest;
import com.dongly.modules.payment.dto.PaymentStatusQueryResponse;
import com.dongly.modules.payment.port.PaymentGatewayPort;
import com.dongly.modules.payment.port.PaymentGatewayRegistry;
import com.dongly.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Service điều phối quy trình thanh toán đa cổng (Payment Orchestrator):
 * - Quản lý vòng đời giao dịch thanh toán (PENDING -> PAID / FAILED / EXPIRED).
 * - Xử lý idempotency key và chống thanh toán/callback trùng lặp.
 * - Gọi adapter ngoài transaction cơ sở dữ liệu.
 * - Cập nhật trạng thái Booking và phát hành Ticket điện tử khi thanh toán thành công.
 * - Xử lý trường hợp thanh toán thành công muộn khi đơn giữ chỗ đã hết hạn.
 */
@Slf4j
@Service
public class PaymentOrchestratorService {

    public static final int PAYMENT_TIMEOUT_MINUTES = 15;

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGatewayRegistry paymentGatewayRegistry;
    private final TicketIssuanceService ticketIssuanceService;

    public PaymentOrchestratorService(
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            PaymentGatewayRegistry paymentGatewayRegistry,
            TicketIssuanceService ticketIssuanceService
    ) {
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.paymentGatewayRegistry = paymentGatewayRegistry;
        this.ticketIssuanceService = ticketIssuanceService;
    }

    /**
     * Khởi tạo giao dịch thanh toán trực tuyến qua cổng.
     */
    @Transactional
    public PaymentInitResponse initiateOnlinePayment(PaymentInitiateRequest request, CurrentUser currentUser) {
        UUID bookingId = request.getBookingId();
        String gatewayProvider = request.getGatewayProvider().trim().toUpperCase();

        // 1. Kiểm tra đơn đặt chỗ
        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("đơn đặt vé", bookingId));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new AppException(ErrorCode.BOOKING_ALREADY_CONFIRMED, "Đơn đặt vé đã hoàn tất xác nhận thanh toán trước đó");
        }
        if (booking.getStatus() != BookingStatus.HELD) {
            throw new BusinessRuleException("Đơn đặt vé đang ở trạng thái " + booking.getStatus() + ", không thể thực hiện thanh toán");
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (booking.getHoldExpiresAt().isBefore(now)) {
            throw new AppException(ErrorCode.SEAT_HOLD_EXPIRED, "Thời hạn giữ ghế 10 phút đã kết thúc, đơn đặt chỗ đã hết hiệu lực");
        }

        // 2. Kiểm tra Idempotency key (nếu client truyền lên)
        String idempotencyKey = request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()
                ? request.getIdempotencyKey().trim()
                : null;

        if (idempotencyKey != null) {
            Optional<Payment> existingPaymentOpt = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existingPaymentOpt.isPresent()) {
                Payment existing = existingPaymentOpt.get();
                if (existing.getStatus() == PaymentStatus.PAID) {
                    throw new AppException(ErrorCode.BOOKING_ALREADY_CONFIRMED, "Giao dịch với Idempotency Key này đã được thanh toán thành công");
                }
                // Nếu đang PENDING và chưa hết hạn, trả về kết quả thanh toán hiện tại (Idempotent retry)
                if (existing.getStatus() == PaymentStatus.PENDING && existing.getExpiredAt() != null && existing.getExpiredAt().isAfter(now)) {
                    log.info("Client retry thanh toán với Idempotency Key {}: trả về paymentUrl hiện hữu", idempotencyKey);
                    return toInitResponse(existing, booking);
                }
            }
        }

        // 3. Lấy Gateway Port tương ứng
        PaymentGatewayPort gatewayPort = paymentGatewayRegistry.getGateway(gatewayProvider);

        // 4. Sinh mã giao dịch nội bộ duy nhất
        String transactionCode = generateTransactionCode(now);

        // Thời hạn hết hạn của link thanh toán: không được vượt quá thời hạn giữ chỗ của booking
        OffsetDateTime paymentExpiresAt = now.plusMinutes(PAYMENT_TIMEOUT_MINUTES);
        if (paymentExpiresAt.isAfter(booking.getHoldExpiresAt())) {
            paymentExpiresAt = booking.getHoldExpiresAt();
        }

        String staffUsername = currentUser != null ? currentUser.username() : "ONLINE_CUSTOMER";

        PaymentMethod method = request.getPaymentMethod() != null ? request.getPaymentMethod() : PaymentMethod.ONLINE_GATEWAY;

        // 5. Lưu bản ghi Payment ở trạng thái PENDING
        Payment payment = Payment.builder()
                .booking(booking)
                .paymentMethod(method)
                .status(PaymentStatus.PENDING)
                .amount(booking.getTotalAmount())
                .transactionCode(transactionCode)
                .gatewayProvider(gatewayProvider)
                .idempotencyKey(idempotencyKey)
                .expiredAt(paymentExpiresAt)
                .receivedBy(staffUsername)
                .note(request.getNote())
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        // 6. Chuẩn bị lệnh gọi Gateway (ngoài việc khóa DB)
        PaymentInitCommand command = PaymentInitCommand.builder()
                .transactionCode(transactionCode)
                .bookingId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .amount(booking.getTotalAmount())
                .orderInfo(String.format("Thanh toan ve xe Dong Ly [%s]", booking.getBookingCode()))
                .clientIp(request.getClientIp() != null ? request.getClientIp() : "127.0.0.1")
                .returnUrl(request.getReturnUrl())
                .cancelUrl(request.getCancelUrl())
                .expiresAt(paymentExpiresAt)
                .build();

        PaymentInitResult initResult;
        try {
            initResult = gatewayPort.initiatePayment(command);
        } catch (Exception e) {
            savedPayment.setStatus(PaymentStatus.FAILED);
            savedPayment.setFailureReason("Lỗi khi kết nối tới cổng thanh toán: " + e.getMessage());
            paymentRepository.save(savedPayment);
            throw e;
        }

        // 7. Cập nhật URL thanh toán và mã QR từ gateway
        savedPayment.setPaymentUrl(initResult.getPaymentUrl());
        savedPayment.setGatewayTransactionId(initResult.getGatewayTransactionId());
        Payment finalPayment = paymentRepository.save(savedPayment);

        log.info("Khởi tạo thanh toán trực tuyến thành công: txnCode={}, gateway={}, bookingCode={}",
                transactionCode, gatewayProvider, booking.getBookingCode());

        PaymentInitResponse response = toInitResponse(finalPayment, booking);
        response.setQrCodeData(initResult.getQrCodeData());
        return response;
    }

    /**
     * Xử lý Callback / Webhook / IPN từ cổng thanh toán.
     * Sử dụng Pessimistic Lock trên bản ghi Payment để bảo đảm idempotency và chống xử lý trùng lặp song song.
     */
    @Transactional
    public PaymentCallbackResponse processGatewayCallback(String gatewayProvider, Map<String, String> params, String rawBody) {
        PaymentGatewayPort gatewayPort = paymentGatewayRegistry.getGateway(gatewayProvider);

        // 1. Xác minh chữ ký số thông qua adapter
        GatewayCallbackResult callbackResult = gatewayPort.verifyAndProcessCallback(params, rawBody);

        String transactionCode = callbackResult.getTransactionCode();
        if (transactionCode == null || transactionCode.isBlank()) {
            log.warn("Callback từ cổng {} thiếu mã transactionCode", gatewayProvider);
            return PaymentCallbackResponse.builder()
                    .status(PaymentStatus.FAILED)
                    .message("Thiếu mã giao dịch transactionCode")
                    .build();
        }

        // 2. Khóa bi quan (Pessimistic Lock) trên bản ghi Payment để chống race condition khi gateway gửi IPN trùng
        Payment payment = paymentRepository.findByTransactionCodeForUpdate(transactionCode)
                .orElse(null);

        if (payment == null) {
            log.warn("Callback cho giao dịch không tồn tại trong hệ thống: txnCode={}", transactionCode);
            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .status(PaymentStatus.FAILED)
                    .message("Không tìm thấy giao dịch thanh toán trong hệ thống")
                    .build();
        }

        Booking booking = payment.getBooking();

        // 3. Kiểm tra chữ ký số
        if (!callbackResult.isValidSignature()) {
            payment.setRawCallbackPayload(rawBody);
            payment.setFailureReason("Chữ ký số callback không hợp lệ (Invalid Signature)");
            paymentRepository.save(payment);
            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .bookingCode(booking.getBookingCode())
                    .status(PaymentStatus.FAILED)
                    .message("Chữ ký số callback không hợp lệ")
                    .build();
        }

        // 4. Kiểm tra Idempotency: Giao dịch đã được ghi nhận PAID trước đó
        if (payment.getStatus() == PaymentStatus.PAID) {
            log.info("Callback lặp (Duplicate Callback) cho giao dịch đã thanh toán thành công: txnCode={}", transactionCode);
            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .bookingCode(booking.getBookingCode())
                    .status(PaymentStatus.PAID)
                    .gatewayTransactionId(payment.getGatewayTransactionId())
                    .message("Giao dịch đã được ghi nhận thanh toán thành công trước đó (Idempotent)")
                    .build();
        }

        // 5. Kiểm tra tính toàn vẹn số tiền
        if (callbackResult.getAmount() != null && callbackResult.getAmount().compareTo(payment.getAmount()) != 0) {
            log.error("CẢNH BÁO GIAN LẬN: Số tiền trong callback ({}) không khớp với số tiền đơn hàng ({})! txnCode={}",
                    callbackResult.getAmount(), payment.getAmount(), transactionCode);
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(String.format("Lệch số tiền: Gateway báo %s, Đơn hàng yêu cầu %s",
                    callbackResult.getAmount().toPlainString(), payment.getAmount().toPlainString()));
            payment.setRawCallbackPayload(rawBody);
            paymentRepository.save(payment);

            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .bookingCode(booking.getBookingCode())
                    .status(PaymentStatus.FAILED)
                    .message("Số tiền thanh toán không khớp với hóa đơn")
                    .build();
        }

        OffsetDateTime now = OffsetDateTime.now();

        // 6. Xử lý trường hợp Cổng thanh toán báo THẤT BẠI hoặc HỦY
        if (!callbackResult.isSuccess()) {
            log.info("Cổng thanh toán báo giao dịch thất bại: txnCode={}, responseCode={}",
                    transactionCode, callbackResult.getResponseCode());
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Cổng thanh toán phản hồi thất bại: " + callbackResult.getMessage());
            payment.setGatewayTransactionId(callbackResult.getGatewayTransactionId());
            payment.setRawCallbackPayload(rawBody);
            paymentRepository.save(payment);

            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .bookingCode(booking.getBookingCode())
                    .status(PaymentStatus.FAILED)
                    .gatewayTransactionId(callbackResult.getGatewayTransactionId())
                    .message("Thanh toán thất bại: " + callbackResult.getMessage())
                    .build();
        }

        // 7. Xử lý trường hợp Cổng báo THÀNH CÔNG nhưng Booking ĐÃ HẾT HẠN (Late Payment Success)
        if (booking.getStatus() == BookingStatus.EXPIRED || booking.getStatus() == BookingStatus.CANCELLED) {
            log.warn("THANH TOÁN THÀNH CÔNG MUỘN: Tiền đã trừ nhưng đơn booking {} đã hết hạn/bị hủy! txnCode={}",
                    booking.getBookingCode(), transactionCode);

            payment.setStatus(PaymentStatus.PAID);
            payment.setPaidAt(callbackResult.getPaidAt() != null ? callbackResult.getPaidAt() : now);
            payment.setGatewayTransactionId(callbackResult.getGatewayTransactionId());
            payment.setRawCallbackPayload(rawBody);
            payment.setNote("THANH TOÁN THÀNH CÔNG MUỘN: Đơn giữ chỗ đã hết hạn trước đó. Cần nhân viên đối soát và hoàn tiền thủ công cho khách.");
            paymentRepository.save(payment);

            return PaymentCallbackResponse.builder()
                    .transactionCode(transactionCode)
                    .bookingCode(booking.getBookingCode())
                    .status(PaymentStatus.PAID)
                    .gatewayTransactionId(callbackResult.getGatewayTransactionId())
                    .message("Thanh toán thành công muộn khi đơn vé đã hết hạn. Đã ghi nhận để đối soát hoàn tiền thủ công.")
                    .build();
        }

        // 8. Luồng THÀNH CÔNG CHUẨN: Cập nhật Payment, Booking -> CONFIRMED và Phát hành Vé
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(callbackResult.getPaidAt() != null ? callbackResult.getPaidAt() : now);
        payment.setGatewayTransactionId(callbackResult.getGatewayTransactionId());
        payment.setRawCallbackPayload(rawBody);
        paymentRepository.save(payment);

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setUpdatedBy("GATEWAY_" + gatewayProvider);
        for (BookingItem item : booking.getItems()) {
            item.setStatus(BookingItemStatus.CONFIRMED);
        }
        Booking savedBooking = bookingRepository.save(booking);

        // Phát hành vé điện tử kèm JWT QR signed
        ticketIssuanceService.issueTicketsForBooking(savedBooking, payment.getPaidAt());

        log.info("Xử lý thanh toán thành công hoàn tất: txnCode={}, bookingCode={}, số tiền={}",
                transactionCode, savedBooking.getBookingCode(), payment.getAmount());

        return PaymentCallbackResponse.builder()
                .transactionCode(transactionCode)
                .bookingCode(savedBooking.getBookingCode())
                .status(PaymentStatus.PAID)
                .gatewayTransactionId(payment.getGatewayTransactionId())
                .message("Thanh toán thành công và vé điện tử đã được phát hành")
                .build();
    }

    /**
     * Tra cứu trạng thái giao dịch thanh toán và đồng bộ trực tiếp từ gateway nếu đang PENDING.
     */
    @Transactional
    public PaymentStatusQueryResponse queryAndSyncPaymentStatus(UUID paymentId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("giao dịch thanh toán", paymentId));

        OffsetDateTime now = OffsetDateTime.now();

        // Nếu giao dịch PENDING nhưng đã quá hạn
        if (payment.getStatus() == PaymentStatus.PENDING && payment.getExpiredAt() != null && payment.getExpiredAt().isBefore(now)) {
            payment.setStatus(PaymentStatus.EXPIRED);
            payment.setFailureReason("Giao dịch quá thời hạn chờ thanh toán");
            payment = paymentRepository.save(payment);
        }

        // Nếu vẫn PENDING và có gateway provider, gọi gateway để đối soát trạng thái thời gian thực
        if (payment.getStatus() == PaymentStatus.PENDING && payment.getGatewayProvider() != null) {
            try {
                PaymentGatewayPort port = paymentGatewayRegistry.getGateway(payment.getGatewayProvider());
                GatewayQueryResult queryResult = port.queryTransaction(payment.getTransactionCode(), payment.getGatewayTransactionId());
                if (queryResult != null && queryResult.getStatus() == PaymentStatus.PAID) {
                    // Gateway xác nhận đã trả tiền, xử lý như một callback thành công
                    payment.setStatus(PaymentStatus.PAID);
                    payment.setPaidAt(queryResult.getPaidAt() != null ? queryResult.getPaidAt() : now);
                    payment.setGatewayTransactionId(queryResult.getGatewayTransactionId());
                    payment = paymentRepository.save(payment);

                    Booking booking = payment.getBooking();
                    if (booking.getStatus() == BookingStatus.HELD) {
                        booking.setStatus(BookingStatus.CONFIRMED);
                        booking.setUpdatedBy("SYNC_" + payment.getGatewayProvider());
                        for (BookingItem item : booking.getItems()) {
                            item.setStatus(BookingItemStatus.CONFIRMED);
                        }
                        Booking savedBooking = bookingRepository.save(booking);
                        ticketIssuanceService.issueTicketsForBooking(savedBooking, payment.getPaidAt());
                    }
                }
            } catch (Exception e) {
                log.warn("Không thể đồng bộ trạng thái từ gateway {}: {}", payment.getGatewayProvider(), e.getMessage());
            }
        }

        return toStatusResponse(payment);
    }

    /**
     * Tra cứu theo mã giao dịch nội bộ (transactionCode).
     */
    @Transactional(readOnly = true)
    public PaymentStatusQueryResponse getByTransactionCode(String transactionCode) {
        Payment payment = paymentRepository.findByTransactionCode(transactionCode)
                .orElseThrow(() -> new ResourceNotFoundException("giao dịch thanh toán với mã: " + transactionCode));
        return toStatusResponse(payment);
    }

    private PaymentInitResponse toInitResponse(Payment payment, Booking booking) {
        return PaymentInitResponse.builder()
                .paymentId(payment.getId())
                .transactionCode(payment.getTransactionCode())
                .bookingId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .amount(payment.getAmount())
                .gatewayProvider(payment.getGatewayProvider())
                .status(payment.getStatus())
                .paymentUrl(payment.getPaymentUrl())
                .expiredAt(payment.getExpiredAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }

    private PaymentStatusQueryResponse toStatusResponse(Payment payment) {
        Booking booking = payment.getBooking();
        return PaymentStatusQueryResponse.builder()
                .paymentId(payment.getId())
                .transactionCode(payment.getTransactionCode())
                .bookingId(booking != null ? booking.getId() : null)
                .bookingCode(booking != null ? booking.getBookingCode() : null)
                .paymentMethod(payment.getPaymentMethod())
                .gatewayProvider(payment.getGatewayProvider())
                .gatewayTransactionId(payment.getGatewayTransactionId())
                .status(payment.getStatus())
                .amount(payment.getAmount())
                .paidAt(payment.getPaidAt())
                .failureReason(payment.getFailureReason())
                .expiredAt(payment.getExpiredAt())
                .build();
    }

    private String generateTransactionCode(OffsetDateTime time) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyMMdd");
        return "PAY-" + time.format(fmt) + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
