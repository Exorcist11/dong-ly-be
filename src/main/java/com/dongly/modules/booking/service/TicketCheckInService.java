package com.dongly.modules.booking.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.common.exception.ResourceNotFoundException;
import com.dongly.modules.booking.dto.TicketCheckInRequest;
import com.dongly.modules.booking.dto.TicketCheckInResponse;
import com.dongly.modules.booking.dto.TicketCheckInResponse.Result;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.repository.TripRepository;
import com.dongly.security.CurrentUser;
import com.dongly.security.QrTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;

/** Soát vé: xác nhận khách lên xe bằng mã QR hoặc chọn trực tiếp trong danh sách hành khách. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketCheckInService {

    /** Chỉ mở soát vé gần giờ chạy để không soát nhầm chuyến cùng giờ của ngày khác. */
    static final Duration OPENS_BEFORE = Duration.ofHours(12);
    static final Duration CLOSES_AFTER = Duration.ofHours(24);

    private final TicketRepository ticketRepository;
    private final TripRepository tripRepository;
    private final QrTokenService qrTokenService;

    @Transactional
    public TicketCheckInResponse checkIn(TicketCheckInRequest request, CurrentUser currentUser) {
        Trip trip = tripRepository.findById(request.tripId())
                .orElseThrow(() -> new ResourceNotFoundException("chuyến xe", request.tripId()));
        OffsetDateTime now = OffsetDateTime.now();
        requireOpen(trip, now);

        // Khóa dòng vé: hai máy quét cùng một mã thì chỉ một máy được nhận
        Ticket ticket = lock(request.hasQrCode() ? ticketCodeFromQr(request.qrCode().trim()) : request.ticketCode());

        if (!trip.getId().equals(ticket.getBookingItem().getTrip().getId())) {
            return TicketCheckInResponse.of(Result.WRONG_TRIP, ticket);
        }
        if (ticket.getStatus() == TicketStatus.CANCELLED
                || ticket.getBookingItem().getStatus() != BookingItemStatus.CONFIRMED) {
            return TicketCheckInResponse.of(Result.CANCELLED, ticket);
        }
        if (ticket.getStatus() == TicketStatus.CHECKED_IN) {
            return TicketCheckInResponse.of(Result.ALREADY_CHECKED_IN, ticket);
        }

        ticket.setStatus(TicketStatus.CHECKED_IN);
        ticket.setCheckedInAt(now);
        ticket.setCheckedInBy(currentUser.username());
        log.info("Soát vé {} lên chuyến {}, nhân viên {}, {}", ticket.getTicketCode(), trip.getCode(),
                currentUser.username(), request.hasQrCode() ? "quét QR" : "chọn tay");
        return TicketCheckInResponse.of(Result.ACCEPTED, ticket);
    }

    /** Hoàn tác khi soát nhầm khách. */
    @Transactional
    public void undo(String ticketCode, CurrentUser currentUser) {
        Ticket ticket = lock(ticketCode);
        if (ticket.getStatus() != TicketStatus.CHECKED_IN) {
            throw new BusinessRuleException("Vé này chưa được soát nên không có gì để hoàn tác");
        }
        requireOpen(ticket.getBookingItem().getTrip(), OffsetDateTime.now());
        log.info("Hoàn tác soát vé {}, nhân viên {}, trước đó do {} soát lúc {}", ticket.getTicketCode(),
                currentUser.username(), ticket.getCheckedInBy(), ticket.getCheckedInAt());
        ticket.setStatus(TicketStatus.ISSUED);
        ticket.setCheckedInAt(null);
        ticket.setCheckedInBy(null);
    }

    private void requireOpen(Trip trip, OffsetDateTime now) {
        if (trip.getStatus() == TripStatus.CANCELLED) {
            throw new BusinessRuleException("Chuyến xe đã hủy, không soát vé được");
        }
        if (trip.getStatus() == TripStatus.COMPLETED || now.isAfter(trip.getDepartureTime().plus(CLOSES_AFTER))) {
            throw new BusinessRuleException("Chuyến xe đã kết thúc, không soát vé được nữa");
        }
        if (now.isBefore(trip.getDepartureTime().minus(OPENS_BEFORE))) {
            throw new BusinessRuleException("Chưa tới giờ soát vé. Chuyến này mở soát vé trước giờ chạy "
                    + OPENS_BEFORE.toHours() + " tiếng");
        }
    }

    private Ticket lock(String ticketCode) {
        return ticketRepository.findByTicketCodeForUpdate(ticketCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy vé này trong hệ thống"));
    }

    private String ticketCodeFromQr(String qrCode) {
        try {
            return qrTokenService.verifiedTicketCode(qrCode);
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mã QR không phải vé của Đông Lý hoặc đã hết hạn");
        }
    }
}
