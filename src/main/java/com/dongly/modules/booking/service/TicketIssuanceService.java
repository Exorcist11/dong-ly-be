package com.dongly.modules.booking.service;

import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.security.QrTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Dịch vụ phát hành vé điện tử (Ticket) kèm mã QR JWT có chữ ký số.
 */
@Slf4j
@Service
public class TicketIssuanceService {

    private final TicketRepository ticketRepository;
    private final QrTokenService qrTokenService;

    public TicketIssuanceService(TicketRepository ticketRepository, QrTokenService qrTokenService) {
        this.ticketRepository = ticketRepository;
        this.qrTokenService = qrTokenService;
    }

    /**
     * Phát hành vé điện tử cho toàn bộ các BookingItem trong đơn booking.
     * Idempotent: Nếu một BookingItem đã có vé, không tạo vé trùng.
     */
    @Transactional
    public List<Ticket> issueTicketsForBooking(Booking booking, OffsetDateTime issuedAt) {
        if (issuedAt == null) {
            issuedAt = OffsetDateTime.now();
        }

        List<Ticket> issuedTickets = new ArrayList<>();
        OffsetDateTime departureTime = booking.getTrip() != null ? booking.getTrip().getDepartureTime() : null;
        String tripCode = booking.getTrip() != null ? booking.getTrip().getCode() : "TRP-UNKNOWN";

        for (BookingItem item : booking.getItems()) {
            // Kiểm tra xem đã có vé cho booking item này chưa
            var existingOpt = ticketRepository.findByBookingItemId(item.getId());
            if (existingOpt.isPresent()) {
                issuedTickets.add(existingOpt.get());
                continue;
            }

            UUID ticketId = UUID.randomUUID();
            String ticketCode = generateTicketCode(issuedAt, item.getSeatCode());

            String jwtQrData = qrTokenService.generateTicketQrToken(
                    ticketId,
                    ticketCode,
                    booking.getBookingCode(),
                    tripCode,
                    item.getSeatCode(),
                    departureTime,
                    issuedAt
            );

            Ticket ticket = Ticket.builder()
                    .id(ticketId)
                    .ticketCode(ticketCode)
                    .bookingItem(item)
                    .qrCodeData(jwtQrData)
                    .status(TicketStatus.ISSUED)
                    .issuedAt(issuedAt)
                    .build();

            Ticket saved = ticketRepository.save(ticket);
            issuedTickets.add(saved);
        }

        log.info("Đã phát hành {} vé điện tử cho đơn {}", issuedTickets.size(), booking.getBookingCode());
        return issuedTickets;
    }

    /**
     * Ký lại mã QR theo thông tin ghế hiện tại, giữ nguyên mã vé.
     */
    @Transactional
    public Ticket reissueQr(Ticket ticket, OffsetDateTime issuedAt) {
        BookingItem item = ticket.getBookingItem();
        ticket.setQrCodeData(qrTokenService.generateTicketQrToken(
                ticket.getId(),
                ticket.getTicketCode(),
                item.getBooking().getBookingCode(),
                item.getTrip().getCode(),
                item.getSeatCode(),
                item.getTrip().getDepartureTime(),
                issuedAt
        ));
        return ticketRepository.save(ticket);
    }

    private String generateTicketCode(OffsetDateTime time, String seatCode) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyMMdd");
        String prefix = "TK-" + time.format(fmt) + "-" + seatCode + "-";
        return prefix + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }
}
