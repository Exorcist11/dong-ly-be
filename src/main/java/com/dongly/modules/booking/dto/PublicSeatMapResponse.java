package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.SeatOccupancyStatus;
import com.dongly.modules.fleet.entity.SeatType;
import com.dongly.modules.route.entity.RouteStopType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Sơ đồ ghế cho khách: chỉ cho biết ghế còn chọn được hay không, không lộ lý do ghế bị chiếm.
 */
public record PublicSeatMapResponse(
        UUID tripId,
        String routeName,
        OffsetDateTime departureTime,
        OffsetDateTime estimatedArrivalTime,
        String vehicleType,
        int totalFloors,
        int totalRows,
        int totalColumns,
        int maxSeatsPerBooking,
        int holdMinutes,
        List<Seat> seats,
        List<Stop> stops
) {
    public record Seat(UUID seatId, String seatCode, int floor, int rowIndex, int columnIndex,
                       SeatType seatType, BigDecimal price, boolean available) {
    }

    public record Stop(UUID routeStopId, String name, String address, RouteStopType stopType,
                       int sequence, BigDecimal extraPrice) {
    }

    public static PublicSeatMapResponse from(CrmTripSeatMapResponse map, int maxSeatsPerBooking, int holdMinutes) {
        return new PublicSeatMapResponse(
                map.getTripId(), map.getRouteName(), map.getDepartureTime(), map.getEstimatedArrivalTime(),
                map.getVehicleType(), map.getTotalFloors(), map.getTotalRows(), map.getTotalColumns(),
                maxSeatsPerBooking, holdMinutes,
                map.getSeats().stream().map(s -> new Seat(s.getSeatId(), s.getSeatCode(), s.getFloor(),
                        s.getRowIndex(), s.getColumnIndex(), s.getSeatType(), s.getCalculatedPrice(),
                        s.getOccupancyStatus() == SeatOccupancyStatus.AVAILABLE)).toList(),
                map.getStops().stream().map(s -> new Stop(s.getRouteStopId(), s.getName(), s.getAddress(),
                        s.getStopType(), s.getSequence(),
                        s.getExtraPrice() != null ? s.getExtraPrice() : BigDecimal.ZERO)).toList());
    }
}
