package com.dongly.modules.booking.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.common.exception.ResourceNotFoundException;
import com.dongly.modules.booking.dto.TicketResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.security.QrTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Service xử lý các nghiệp vụ truy vấn, làm mới QR và tra cứu vé điện tử.
 */
@Slf4j
@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final BookingRepository bookingRepository;
    private final QrTokenService qrTokenService;

    public TicketService(
            TicketRepository ticketRepository,
            BookingRepository bookingRepository,
            QrTokenService qrTokenService
    ) {
        this.ticketRepository = ticketRepository;
        this.bookingRepository = bookingRepository;
        this.qrTokenService = qrTokenService;
    }

    /**
     * Lấy danh sách vé điện tử của một booking ID (Dành cho CRM).
     */
    @Transactional(readOnly = true)
    public List<TicketResponse> getTicketsByBookingId(UUID bookingId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new ResourceNotFoundException("đơn đặt vé", bookingId);
        }
        List<Ticket> tickets = ticketRepository.findByBookingId(bookingId);
        return tickets.stream().map(TicketResponse::fromEntity).toList();
    }

    /**
     * Tra cứu chi tiết vé theo mã vé (ticketCode).
     */
    @Transactional(readOnly = true)
    public TicketResponse getTicketByCode(String ticketCode) {
        if (ticketCode == null || ticketCode.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mã vé không được để trống");
        }
        Ticket ticket = ticketRepository.findByTicketCodeWithDetails(ticketCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("vé điện tử", ticketCode));

        return TicketResponse.fromEntity(ticket);
    }

    /**
     * Làm mới mã JWT QR khi token cũ bị hết hạn hoặc cần cấp lại mã bảo mật.
     */
    @Transactional
    public TicketResponse refreshTicketQr(String ticketCode) {
        if (ticketCode == null || ticketCode.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mã vé không được để trống");
        }
        Ticket ticket = ticketRepository.findByTicketCodeWithDetails(ticketCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("vé điện tử", ticketCode));

        if (ticket.getStatus() == TicketStatus.CANCELLED) {
            throw new AppException(ErrorCode.INVALID_STATUS_TRANSITION, "Vé điện tử đã bị hủy, không thể cấp mới mã QR");
        }

        var item = ticket.getBookingItem();
        var booking = item != null ? item.getBooking() : null;
        var trip = item != null ? item.getTrip() : null;

        String bookingCode = booking != null ? booking.getBookingCode() : "DL-UNKNOWN";
        String tripCode = trip != null ? trip.getCode() : "TRP-UNKNOWN";
        String seatCode = item != null ? item.getSeatCode() : "SEAT-UNKNOWN";
        OffsetDateTime departureTime = trip != null ? trip.getDepartureTime() : null;
        OffsetDateTime now = OffsetDateTime.now();

        String newJwtQr = qrTokenService.generateTicketQrToken(
                ticket.getId(),
                ticket.getTicketCode(),
                bookingCode,
                tripCode,
                seatCode,
                departureTime,
                now
        );

        ticket.setQrCodeData(newJwtQr);
        Ticket updated = ticketRepository.save(ticket);
        log.info("Đã cấp mới mã QR JWT cho vé {}", ticket.getTicketCode());

        return TicketResponse.fromEntity(updated);
    }

    /**
     * Tra cứu vé công khai cho Khách hàng:
     * Xác thực theo cặp (bookingCode, phone) để ngăn chặn IDOR.
     */
    @Transactional(readOnly = true)
    public List<TicketResponse> lookupCustomerTickets(String bookingCode, String phone) {
        if (bookingCode == null || bookingCode.isBlank() || phone == null || phone.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mã đơn đặt vé và số điện thoại không được để trống");
        }

        Booking booking = bookingRepository.findByBookingCode(bookingCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy đơn đặt vé với thông tin đã cung cấp"));

        String customerPhone = booking.getCustomer() != null ? booking.getCustomer().getPhone() : "";
        String cleanPhone = normalizePhone(phone);

        // So khớp số điện thoại người đặt hoặc số điện thoại hành khách trong đơn
        // Bắt buộc khớp toàn bộ số: so khớp phần đuôi cho phép dò vé chỉ với một chữ số cuối
        boolean phoneMatchesCustomer = !cleanPhone.isEmpty() && cleanPhone.equals(normalizePhone(customerPhone));
        boolean phoneMatchesPassenger = !cleanPhone.isEmpty() && booking.getItems().stream()
                .anyMatch(item -> cleanPhone.equals(normalizePhone(item.getPassengerPhone())));

        if (!phoneMatchesCustomer && !phoneMatchesPassenger) {
            throw new AppException(ErrorCode.ACCESS_DENIED, "Số điện thoại không khớp với thông tin đơn đặt vé");
        }

        List<Ticket> tickets = ticketRepository.findByBookingId(booking.getId());
        return tickets.stream().map(TicketResponse::fromEntity).toList();
    }

    /** Đưa số điện thoại về dạng 0xxxxxxxxx: bỏ ký tự ngăn cách và đổi đầu số +84/84. */
    static String normalizePhone(String phone) {
        if (phone == null) {
            return "";
        }
        String digits = phone.replaceAll("\\D", "");
        return digits.startsWith("84") && digits.length() == 11 ? "0" + digits.substring(2) : digits;
    }
}
