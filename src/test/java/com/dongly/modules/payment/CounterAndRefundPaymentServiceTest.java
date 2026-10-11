package com.dongly.modules.payment;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Customer;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.booking.service.TicketIssuanceService;
import com.dongly.modules.payment.dto.CounterPaymentRequest;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.dto.PaymentAuditLogResponse;
import com.dongly.modules.payment.dto.VietQrConfirmRequest;
import com.dongly.modules.payment.entity.PaymentAuditLog;
import com.dongly.modules.payment.repository.PaymentAuditLogRepository;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CounterAndRefundPaymentServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentAuditLogRepository auditLogRepository;

    @Mock
    private TicketIssuanceService ticketIssuanceService;

    @InjectMocks
    private CounterAndRefundPaymentService paymentService;

    private CurrentUser staffUser;
    private Booking heldBooking;
    private Booking cancelledBooking;

    @BeforeEach
    void setUp() {
        staffUser = new CurrentUser(UUID.randomUUID(), "staff_counter", "staff@dongly.vn", Set.of("STAFF"), Set.of("PAYMENT_MANAGE", "BOOKING_MANAGE"));

        Customer customer = Customer.builder()
                .id(UUID.randomUUID())
                .fullName("Trần Thị Mai")
                .phone("0988776655")
                .build();

        BookingItem item = BookingItem.builder()
                .id(UUID.randomUUID())
                .seatCode("A01")
                .basePrice(new BigDecimal("250000"))
                .finalPrice(new BigDecimal("250000"))
                .status(BookingItemStatus.HELD)
                .build();

        heldBooking = Booking.builder()
                .id(UUID.randomUUID())
                .bookingCode("DL-261011-0088")
                .customer(customer)
                .items(List.of(item))
                .totalAmount(new BigDecimal("250000"))
                .status(BookingStatus.HELD)
                .holdExpiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        item.setBooking(heldBooking);

        cancelledBooking = Booking.builder()
                .id(UUID.randomUUID())
                .bookingCode("DL-261011-0099")
                .customer(customer)
                .items(List.of(item))
                .totalAmount(new BigDecimal("250000"))
                .status(BookingStatus.CANCELLED)
                .build();
    }

    @Test
    @DisplayName("Thu tiền mặt tại quầy thành công: Booking CONFIRMED, phát hành vé, ghi Payment CASH và Audit log")
    void testProcessCounterPayment_Success() {
        CounterPaymentRequest req = CounterPaymentRequest.builder()
                .bookingId(heldBooking.getId())
                .receiptNumber("PT-20261011-999")
                .note("Thu tiền mặt quầy vé Bến xe Giáp Bát")
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(heldBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.empty());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        Ticket ticket = Ticket.builder()
                .id(UUID.randomUUID())
                .ticketCode("TK-261011-A01-1234")
                .bookingItem(heldBooking.getItems().get(0))
                .status(TicketStatus.ISSUED)
                .build();
        when(ticketIssuanceService.issueTicketsForBooking(any(Booking.class), any())).thenReturn(List.of(ticket));

        BookingResponse response = paymentService.processCounterPayment(req, staffUser);

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(heldBooking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);

        verify(paymentRepository).save(any(Payment.class));
        verify(auditLogRepository).save(any(PaymentAuditLog.class));
        verify(ticketIssuanceService).issueTicketsForBooking(any(Booking.class), any());
    }

    @Test
    @DisplayName("Chặn thu tiền tại quầy nếu đơn đã có giao dịch PAID thành công trước đó")
    void testProcessCounterPayment_AlreadyPaid_ThrowsBusinessRuleException() {
        CounterPaymentRequest req = CounterPaymentRequest.builder()
                .bookingId(heldBooking.getId())
                .build();

        Payment existingPayment = Payment.builder()
                .id(UUID.randomUUID())
                .transactionCode("CTR-ALREADY-PAID")
                .status(PaymentStatus.PAID)
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(heldBooking.getId(), PaymentStatus.PAID))
                .thenReturn(Optional.of(existingPayment));

        assertThatThrownBy(() -> paymentService.processCounterPayment(req, staffUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã có giao dịch thanh toán thành công");
    }

    @Test
    @DisplayName("Xác nhận VietQR thành công: khớp số tiền, lưu transactionCode = bankRef, ghi audit log")
    void testConfirmVietQrPayment_Success() {
        VietQrConfirmRequest req = VietQrConfirmRequest.builder()
                .bookingId(heldBooking.getId())
                .transferredAmount(new BigDecimal("250000"))
                .bankTransactionReference("MB_FT_2610119988")
                .note("Khách chuyển khoản đúng cú pháp")
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(heldBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.empty());
        when(paymentRepository.findByTransactionCode("MB_FT_2610119988")).thenReturn(Optional.empty());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        Ticket ticket = Ticket.builder()
                .id(UUID.randomUUID())
                .ticketCode("TK-261011-A01-1234")
                .bookingItem(heldBooking.getItems().get(0))
                .status(TicketStatus.ISSUED)
                .build();
        when(ticketIssuanceService.issueTicketsForBooking(any(Booking.class), any())).thenReturn(List.of(ticket));

        BookingResponse response = paymentService.confirmVietQrPayment(req, staffUser);

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(paymentRepository).save(any(Payment.class));
        verify(auditLogRepository).save(any(PaymentAuditLog.class));
    }

    @Test
    @DisplayName("Từ chối xác nhận VietQR nếu số tiền thực nhận lệch với tổng tiền vé")
    void testConfirmVietQrPayment_AmountMismatch_ThrowsException() {
        VietQrConfirmRequest req = VietQrConfirmRequest.builder()
                .bookingId(heldBooking.getId())
                .transferredAmount(new BigDecimal("200000")) // Lệch 50k
                .bankTransactionReference("MB_FT_2610119988")
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(heldBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.confirmVietQrPayment(req, staffUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("không khớp với tổng tiền đơn vé");
    }

    @Test
    @DisplayName("Từ chối xác nhận VietQR nếu mã tham chiếu ngân hàng bị trùng lặp")
    void testConfirmVietQrPayment_DuplicateBankRef_ThrowsException() {
        VietQrConfirmRequest req = VietQrConfirmRequest.builder()
                .bookingId(heldBooking.getId())
                .transferredAmount(new BigDecimal("250000"))
                .bankTransactionReference("DUPLICATE_REF_123")
                .build();

        Payment dupPayment = Payment.builder()
                .id(UUID.randomUUID())
                .transactionCode("DUPLICATE_REF_123")
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(heldBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.empty());
        when(paymentRepository.findByTransactionCode("DUPLICATE_REF_123")).thenReturn(Optional.of(dupPayment));

        assertThatThrownBy(() -> paymentService.confirmVietQrPayment(req, staffUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã được ghi nhận trong hệ thống");
    }

    @Test
    @DisplayName("Ghi nhận hoàn tiền thủ công thành công cho đơn CANCELLED: chuyển Payment REFUNDED và ghi audit log")
    void testRecordManualRefund_Success() {
        ManualRefundRequest req = ManualRefundRequest.builder()
                .bookingId(cancelledBooking.getId())
                .refundAmount(new BigDecimal("250000"))
                .reason("Khách báo hoãn chuyến trước 24h")
                .refundReference("REF-261011-001")
                .build();

        Payment paidPayment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(cancelledBooking)
                .status(PaymentStatus.PAID)
                .amount(new BigDecimal("250000"))
                .build();

        when(bookingRepository.findByIdWithDetails(cancelledBooking.getId())).thenReturn(Optional.of(cancelledBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(cancelledBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.of(paidPayment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(auditLogRepository.save(any(PaymentAuditLog.class))).thenAnswer(inv -> {
            PaymentAuditLog a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        PaymentAuditLogResponse res = paymentService.recordManualRefund(req, staffUser);

        assertThat(res).isNotNull();
        assertThat(paidPayment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.getAction()).isEqualTo("MANUAL_REFUND");
        assertThat(res.getAmount()).isEqualByComparingTo("250000");

        verify(auditLogRepository).save(any(PaymentAuditLog.class));
    }

    @Test
    @DisplayName("Từ chối hoàn tiền nếu đơn chưa bị hủy (không phải CANCELLED)")
    void testRecordManualRefund_NotCancelled_ThrowsException() {
        ManualRefundRequest req = ManualRefundRequest.builder()
                .bookingId(heldBooking.getId())
                .refundAmount(new BigDecimal("100000"))
                .reason("Khách yêu cầu hoàn")
                .build();

        when(bookingRepository.findByIdWithDetails(heldBooking.getId())).thenReturn(Optional.of(heldBooking));

        assertThatThrownBy(() -> paymentService.recordManualRefund(req, staffUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã bị hủy (CANCELLED)");
    }

    @Test
    @DisplayName("Từ chối hoàn tiền nếu số tiền hoàn lớn hơn số tiền đã thanh toán gốc")
    void testRecordManualRefund_AmountExceeds_ThrowsException() {
        ManualRefundRequest req = ManualRefundRequest.builder()
                .bookingId(cancelledBooking.getId())
                .refundAmount(new BigDecimal("300000")) // Gốc chỉ 250k
                .reason("Khách yêu cầu")
                .build();

        Payment paidPayment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(cancelledBooking)
                .status(PaymentStatus.PAID)
                .amount(new BigDecimal("250000"))
                .build();

        when(bookingRepository.findByIdWithDetails(cancelledBooking.getId())).thenReturn(Optional.of(cancelledBooking));
        when(paymentRepository.findFirstByBookingIdAndStatus(cancelledBooking.getId(), PaymentStatus.PAID)).thenReturn(Optional.of(paidPayment));

        assertThatThrownBy(() -> paymentService.recordManualRefund(req, staffUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("không được vượt quá số tiền đã thanh toán");
    }
}
