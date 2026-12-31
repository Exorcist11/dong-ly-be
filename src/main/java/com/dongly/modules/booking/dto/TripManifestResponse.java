package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.route.entity.RouteStop;
import com.dongly.modules.trip.entity.Trip;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Danh sách hành khách của chuyến xe, xếp theo thứ tự điểm đón")
public record TripManifestResponse(
        UUID tripId,
        String tripCode,
        String routeName,
        OffsetDateTime departureTime,
        String vehiclePlateNumber,
        String driverName,
        String assistantDriverName,
        int totalPassengers,
        List<Passenger> passengers
) {

    public record Passenger(
            UUID bookingItemId,
            String seatCode,
            String passengerName,
            String passengerPhone,
            String bookingCode,
            String ticketCode,
            TicketStatus ticketStatus,
            OffsetDateTime checkedInAt,
            @Schema(description = "Thứ tự điểm đón trên tuyến, null khi khách lên tại bến")
            Integer pickupSequence,
            String pickupStopName,
            String pickupStopAddress,
            Integer dropoffSequence,
            String dropoffStopName,
            String note
    ) {}

    public static TripManifestResponse of(Trip trip, List<BookingItem> items, Map<UUID, Ticket> tickets) {
        List<Passenger> passengers = items.stream()
                .map(item -> toPassenger(item, tickets.get(item.getId())))
                .sorted(Comparator
                        .comparing(Passenger::pickupSequence, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Passenger::seatCode))
                .toList();
        return new TripManifestResponse(
                trip.getId(),
                trip.getCode(),
                trip.getRoute().getName(),
                trip.getDepartureTime(),
                trip.getVehicle().getPlateNumber(),
                trip.getDriver() != null ? trip.getDriver().getFullName() : null,
                trip.getAssistantDriver() != null ? trip.getAssistantDriver().getFullName() : null,
                passengers.size(),
                passengers
        );
    }

    private static Passenger toPassenger(BookingItem item, Ticket ticket) {
        RouteStop pickup = item.getPickupStop();
        RouteStop dropoff = item.getDropoffStop();
        String phone = item.getPassengerPhone() != null && !item.getPassengerPhone().isBlank()
                ? item.getPassengerPhone()
                : item.getBooking().getCustomer().getPhone();
        return new Passenger(
                item.getId(),
                item.getSeatCode(),
                item.getPassengerName(),
                phone,
                item.getBooking().getBookingCode(),
                ticket != null ? ticket.getTicketCode() : null,
                ticket != null ? ticket.getStatus() : null,
                ticket != null ? ticket.getCheckedInAt() : null,
                pickup != null ? pickup.getSequence() : null,
                pickup != null ? pickup.getStopPoint().getName() : null,
                pickup != null ? pickup.getStopPoint().getAddress() : null,
                dropoff != null ? dropoff.getSequence() : null,
                dropoff != null ? dropoff.getStopPoint().getName() : null,
                item.getBooking().getNote()
        );
    }
}
