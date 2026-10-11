package com.dongly.modules.payment.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.common.exception.ResourceNotFoundException;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.booking.service.TicketIssuanceService;
import com.dongly.modules.payment.dto.CounterPaymentRequest;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.dto.PaymentAuditLogResponse;
import com.dongly.modules.payment.dto.VietQrConfirmRequest;
import com.dongly.modules.payment.entity.PaymentAuditLog;
import com.dongly.modules.payment.repository.PaymentAuditLogRepository;
import com.dongly.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service xử lý thanh toán tại quầy (tiền mặt / chuyển khoản quầy),
 * đối soát & xác nhận VietQR tĩnh, và ghi nhận hoàn tiền thủ công có kiểm soát audit log.
 */
@Slf4j
@Service
public class CounterAndRefundPaymentService {

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAuditLogRepository auditLogRepository;
    private final TicketIssuanceService ticketIssuanceService;

    public CounterAndRefundPaymentService(
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            PaymentAuditLogRepository auditLogRepository,
            TicketIssuanceService ticketIssuanceService
    ) {
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.ticketIssuanceService = ticketIssuanceService;
    }

    /**
     * Thu tiền mặt tại quầy (Counter Cash/POS Payment):
     * - Chỉ áp dụng cho Booking đang HELD.
     * - Số tiền phải thu do Backend tính toán từ booking.totalAmount (không tin client).
     * - Chống thu trùng nếu đã có Payment PAID hoặc booking đã CONFIRMED.
     * - Cập nhật Booking -> CONFIRMED, phát hành vé điện tử có mã QR JWT.
     * - Ghi nhận bản ghi kiểm toán vào payment_audit_logs (action = COUNTER_PAYMENT).
     */
    @Transactional
    public BookingResponse processCounterPayment(CounterPaymentRequest request, CurrentUser currentUser) {
        Booking booking = bookingRepository.findByIdWithDetails(request.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("đơn đặt vé", request.getBookingId()));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new AppException(ErrorCode.BOOKING_ALREADY_CONFIRMED, "Đơn đặt vé đã hoàn tất xác nhận và thanh toán trước đó");
        }
        if (booking.getStatus() != BookingStatus.HELD) {
            throw new AppException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Chỉ có thể thu tiền tại quầy cho đơn đang giữ chỗ (HELD). Trạng thái hiện tại: " + booking.getStatus());
        }

        // Kiểm tra xem đơn đã có thanh toán thành công chưa
        Optional<Payment> existingPaidPayment = paymentRepository.findFirstByBookingIdAndStatus(booking.getId(), PaymentStatus.PAID);
        if (existingPaidPayment.isPresent()) {
            throw new BusinessRuleException("Đơn đặt vé này đã có giao dịch thanh toán thành công: " + existingPaidPayment.get().getTransactionCode());
        }

        OffsetDateTime now = OffsetDateTime.now();
        // Kiểm tra thời hạn giữ chỗ
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(now)) {
            booking.setStatus(BookingStatus.EXPIRED);
            for (BookingItem item : booking.getItems()) {
                item.setStatus(BookingItemStatus.EXPIRED);
            }
            bookingRepository.save(booking);
            throw new AppException(ErrorCode.SEAT_HOLD_EXPIRED, "Thời hạn giữ ghế của đơn này đã hết hạn, không thể thu tiền");
        }

        String staffUsername = currentUser != null ? currentUser.username() : "STAFF";
        BigDecimal amountToCharge = booking.getTotalAmount();

        // Cập nhật trạng thái Booking và Item sang CONFIRMED
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setUpdatedBy(staffUsername);
        for (BookingItem item : booking.getItems()) {
            item.setStatus(BookingItemStatus.CONFIRMED);
        }
        Booking savedBooking = bookingRepository.save(booking);

        // Sinh mã giao dịch quầy duy nhất
        String transactionCode = generateCounterTransactionCode(now);
        String refCode = (request.getReceiptNumber() != null && !request.getReceiptNumber().isBlank())
                ? request.getReceiptNumber().trim()
                : transactionCode;

        Payment payment = Payment.builder()
                .booking(savedBooking)
                .paymentMethod(PaymentMethod.CASH)
                .status(PaymentStatus.PAID)
                .amount(amountToCharge)
                .transactionCode(transactionCode)
                .paidAt(now)
                .receivedBy(staffUsername)
                .note(request.getNote())
                .gatewayProvider("COUNTER_CASH")
                .build();
        Payment savedPayment = paymentRepository.save(payment);

        // Ghi nhận PaymentAuditLog
        PaymentAuditLog auditLog = PaymentAuditLog.builder()
                .payment(savedPayment)
                .booking(savedBooking)
                .action("COUNTER_PAYMENT")
                .fromStatus(PaymentStatus.PENDING)
                .toStatus(PaymentStatus.PAID)
                .amount(amountToCharge)
                .performedBy(staffUsername)
                .referenceCode(refCode)
                .reason(request.getNote() != null ? request.getNote() : "Thu tiền mặt tại quầy giao dịch")
                .createdAt(now)
                .build();
        auditLogRepository.save(auditLog);

        // Phát hành vé điện tử kèm mã QR JWT
        List<Ticket> tickets = ticketIssuanceService.issueTicketsForBooking(savedBooking, now);
        Map<UUID, Ticket> ticketMap = tickets.stream()
                .filter(t -> t.getBookingItem() != null)
                .collect(Collectors.toMap(t -> t.getBookingItem().getId(), Function.identity(), (a, b) -> a));

        log.info("Thu tiền tại quầy thành công: bookingCode={}, amount={} đ, staff={}, txCode={}",
                savedBooking.getBookingCode(), amountToCharge, staffUsername, transactionCode);

        return BookingResponse.fromEntity(savedBooking, ticketMap);
    }

    /**
     * Xác nhận thanh toán chuyển khoản VietQR Static:
     * - Chỉ áp dụng cho Booking đang HELD.
     * - So khớp chính xác số tiền thực nhận với tổng tiền đơn đặt chỗ tại Backend.
     * - Chống xác nhận trùng: kiểm tra mã tham chiếu ngân hàng (bankTransactionReference) chưa từng được ghi nhận.
     * - Cập nhật Booking -> CONFIRMED, phát hành vé điện tử có mã QR JWT.
     * - Ghi nhận bản ghi kiểm toán vào payment_audit_logs (action = VIETQR_CONFIRM).
     */
    @Transactional
    public BookingResponse confirmVietQrPayment(VietQrConfirmRequest request, CurrentUser currentUser) {
        Booking booking = bookingRepository.findByIdWithDetails(request.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("đơn đặt vé", request.getBookingId()));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new AppException(ErrorCode.BOOKING_ALREADY_CONFIRMED, "Đơn đặt vé đã hoàn tất xác nhận và thanh toán trước đó");
        }
        if (booking.getStatus() != BookingStatus.HELD) {
            throw new AppException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Chỉ có thể xác nhận VietQR cho đơn đang giữ chỗ (HELD). Trạng thái hiện tại: " + booking.getStatus());
        }

        // Kiểm tra xem đơn đã có thanh toán thành công chưa
        Optional<Payment> existingPaidPayment = paymentRepository.findFirstByBookingIdAndStatus(booking.getId(), PaymentStatus.PAID);
        if (existingPaidPayment.isPresent()) {
            throw new BusinessRuleException("Đơn đặt vé này đã có giao dịch thanh toán thành công: " + existingPaidPayment.get().getTransactionCode());
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(now)) {
            booking.setStatus(BookingStatus.EXPIRED);
            for (BookingItem item : booking.getItems()) {
                item.setStatus(BookingItemStatus.EXPIRED);
            }
            bookingRepository.save(booking);
            throw new AppException(ErrorCode.SEAT_HOLD_EXPIRED, "Thời hạn giữ ghế của đơn này đã hết hạn, không thể xác nhận");
        }

        // So khớp số tiền thực nhận
        BigDecimal expectedAmount = booking.getTotalAmount();
        if (request.getTransferredAmount().compareTo(expectedAmount) != 0) {
            throw new BusinessRuleException(String.format(
                    "Số tiền chuyển khoản thực nhận (%s đ) không khớp với tổng tiền đơn vé (%s đ)",
                    request.getTransferredAmount().toPlainString(), expectedAmount.toPlainString()));
        }

        // Kiểm tra trùng lặp mã giao dịch ngân hàng
        String bankRef = request.getBankTransactionReference().trim();
        if (paymentRepository.findByTransactionCode(bankRef).isPresent()) {
            throw new BusinessRuleException("Mã giao dịch ngân hàng '" + bankRef + "' đã được ghi nhận trong hệ thống trước đó!");
        }

        String staffUsername = currentUser != null ? currentUser.username() : "STAFF";

        // Cập nhật trạng thái Booking và Item sang CONFIRMED
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setUpdatedBy(staffUsername);
        for (BookingItem item : booking.getItems()) {
            item.setStatus(BookingItemStatus.CONFIRMED);
        }
        Booking savedBooking = bookingRepository.save(booking);

        Payment payment = Payment.builder()
                .booking(savedBooking)
                .paymentMethod(PaymentMethod.VIETQR)
                .status(PaymentStatus.PAID)
                .amount(expectedAmount)
                .transactionCode(bankRef)
                .paidAt(now)
                .receivedBy(staffUsername)
                .note(request.getNote())
                .gatewayProvider("VIETQR_STATIC")
                .build();
        Payment savedPayment = paymentRepository.save(payment);

        // Ghi nhận PaymentAuditLog
        PaymentAuditLog auditLog = PaymentAuditLog.builder()
                .payment(savedPayment)
                .booking(savedBooking)
                .action("VIETQR_CONFIRM")
                .fromStatus(PaymentStatus.PENDING)
                .toStatus(PaymentStatus.PAID)
                .amount(expectedAmount)
                .performedBy(staffUsername)
                .referenceCode(bankRef)
                .reason(request.getNote() != null ? request.getNote() : "Xác nhận chuyển khoản VietQR tĩnh qua sao kê ngân hàng")
                .createdAt(now)
                .build();
        auditLogRepository.save(auditLog);

        // Phát hành vé điện tử kèm mã QR JWT
        List<Ticket> tickets = ticketIssuanceService.issueTicketsForBooking(savedBooking, now);
        Map<UUID, Ticket> ticketMap = tickets.stream()
                .filter(t -> t.getBookingItem() != null)
                .collect(Collectors.toMap(t -> t.getBookingItem().getId(), Function.identity(), (a, b) -> a));

        log.info("Xác nhận VietQR thành công: bookingCode={}, bankRef={}, amount={} đ, staff={}",
                savedBooking.getBookingCode(), bankRef, expectedAmount, staffUsername);

        return BookingResponse.fromEntity(savedBooking, ticketMap);
    }

    /**
     * Ghi nhận hoàn tiền thủ công (Manual Refund):
     * - Chỉ áp dụng khi Booking ở trạng thái CANCELLED.
     * - Kiểm tra đơn đã từng có Payment ở trạng thái PAID.
     * - Kiểm tra số tiền hoàn: không vượt quá số tiền đã thanh toán gốc.
     * - Cập nhật trạng thái Payment -> REFUNDED.
     * - Ghi nhận lịch sử chi tiết vào payment_audit_logs (action = MANUAL_REFUND).
     */
    @Transactional
    public PaymentAuditLogResponse recordManualRefund(ManualRefundRequest request, CurrentUser currentUser) {
        Booking booking = bookingRepository.findByIdWithDetails(request.getBookingId())
                .orElseThrow(() -> new ResourceNotFoundException("đơn đặt vé", request.getBookingId()));

        if (booking.getStatus() != BookingStatus.CANCELLED) {
            throw new BusinessRuleException("Chỉ có thể ghi nhận hoàn tiền cho đơn đặt vé đã bị hủy (CANCELLED). Trạng thái hiện tại: " + booking.getStatus());
        }

        // Tìm giao dịch thanh toán thành công
        Payment paidPayment = paymentRepository.findFirstByBookingIdAndStatus(booking.getId(), PaymentStatus.PAID)
                .orElseThrow(() -> new BusinessRuleException("Đơn đặt vé này không có giao dịch thanh toán thành công nào để thực hiện hoàn tiền"));

        if (request.getRefundAmount().compareTo(paidPayment.getAmount()) > 0) {
            throw new BusinessRuleException(String.format(
                    "Số tiền hoàn (%s đ) không được vượt quá số tiền đã thanh toán gốc (%s đ)",
                    request.getRefundAmount().toPlainString(), paidPayment.getAmount().toPlainString()));
        }

        OffsetDateTime now = OffsetDateTime.now();
        String staffUsername = currentUser != null ? currentUser.username() : "STAFF";

        PaymentStatus fromStatus = paidPayment.getStatus();
        paidPayment.setStatus(PaymentStatus.REFUNDED);
        if (request.getNote() != null) {
            paidPayment.setNote((paidPayment.getNote() != null ? paidPayment.getNote() + " | " : "") + request.getNote());
        }
        Payment updatedPayment = paymentRepository.save(paidPayment);

        PaymentAuditLog auditLog = PaymentAuditLog.builder()
                .payment(updatedPayment)
                .booking(booking)
                .action("MANUAL_REFUND")
                .fromStatus(fromStatus)
                .toStatus(PaymentStatus.REFUNDED)
                .amount(request.getRefundAmount())
                .performedBy(staffUsername)
                .referenceCode(request.getRefundReference())
                .reason(request.getReason())
                .createdAt(now)
                .build();
        PaymentAuditLog savedAudit = auditLogRepository.save(auditLog);

        log.info("Ghi nhận hoàn tiền thủ công thành công: bookingCode={}, refundAmount={} đ, staff={}, reason={}",
                booking.getBookingCode(), request.getRefundAmount(), staffUsername, request.getReason());

        return PaymentAuditLogResponse.fromEntity(savedAudit);
    }

    /**
     * Lấy danh sách lịch sử kiểm toán thanh toán / hoàn tiền của một đơn đặt vé
     */
    @Transactional(readOnly = true)
    public List<PaymentAuditLogResponse> getAuditLogsForBooking(UUID bookingId) {
        return auditLogRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .map(PaymentAuditLogResponse::fromEntity)
                .toList();
    }

    private String generateCounterTransactionCode(OffsetDateTime time) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyMMddHHmmss");
        return "CTR-" + time.format(fmt) + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }
}
