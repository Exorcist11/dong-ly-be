package com.dongly.modules.booking.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Chuyến xe đang mở bán hiển thị cho khách. Không gồm biển số và số ghế đang giữ/đã bán.
 */
public record PublicTripResponse(
        UUID tripId,
        String routeName,
        String originName,
        String destinationName,
        OffsetDateTime departureTime,
        OffsetDateTime estimatedArrivalTime,
        String vehicleType,
        int availableSeats,
        BigDecimal basePrice
) {
    public static PublicTripResponse from(CrmTripSearchResultResponse trip) {
        return new PublicTripResponse(
                trip.getTripId(), trip.getRouteName(), trip.getOriginLocationName(), trip.getDestinationLocationName(),
                trip.getDepartureTime(), trip.getEstimatedArrivalTime(), trip.getVehicleType(),
                trip.getAvailableSeats(), trip.getBasePrice());
    }
}
