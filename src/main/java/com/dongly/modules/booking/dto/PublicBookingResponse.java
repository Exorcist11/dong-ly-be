package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.route.entity.RouteStop;
import com.dongly.modules.trip.entity.Trip;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Đơn đặt vé hiển thị cho khách. Không gồm ID nội bộ, ghi chú của nhân viên hay hồ sơ khách hàng.
 */
public record PublicBookingResponse(
        String bookingCode,
        BookingStatus status,
        OffsetDateTime holdExpiresAt,
        boolean cancellable,
        String routeName,
        OffsetDateTime departureTime,
        String vehiclePlateNumber,
        BigDecimal totalAmount,
        List<Item> items
) {
    public record Item(String seatCode, String passengerName, String pickupStopName, String dropoffStopName,
                       BigDecimal price, String ticketCode, TicketStatus ticketStatus, String qrCodeData) {
    }

    public static PublicBookingResponse from(Booking booking, Map<UUID, Ticket> ticketsByItemId, OffsetDateTime now) {
        boolean held = booking.getStatus() == BookingStatus.HELD;
        // Đơn quá hạn có thể chưa được scheduler chuyển trạng thái
        boolean holdExpired = held && !booking.getHoldExpiresAt().isAfter(now);
        Trip trip = booking.getTrip();
        boolean confirmed = booking.getStatus() == BookingStatus.CONFIRMED;
        return new PublicBookingResponse(
                booking.getBookingCode(),
                holdExpired ? BookingStatus.EXPIRED : booking.getStatus(),
                held && !holdExpired ? booking.getHoldExpiresAt() : null,
                held && !holdExpired && booking.getChannel() == BookingChannel.ONLINE,
                trip.getRoute().getName(),
                trip.getDepartureTime(),
                confirmed ? trip.getVehicle().getPlateNumber() : null,
                booking.getTotalAmount(),
                booking.getItems().stream()
                        .sorted(Comparator.comparing(BookingItem::getSeatCode))
                        .map(item -> toItem(item, ticketsByItemId.get(item.getId())))
                        .toList());
    }

    private static Item toItem(BookingItem item, Ticket ticket) {
        return new Item(item.getSeatCode(), item.getPassengerName(),
                stopName(item.getPickupStop()), stopName(item.getDropoffStop()), item.getFinalPrice(),
                ticket != null ? ticket.getTicketCode() : null,
                ticket != null ? ticket.getStatus() : null,
                ticket != null && ticket.getStatus() == TicketStatus.ISSUED ? ticket.getQrCodeData() : null);
    }

    private static String stopName(RouteStop stop) {
        return stop != null && stop.getStopPoint() != null ? stop.getStopPoint().getName() : null;
    }
}
