package com.dongly.modules.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Điều kiện tìm chuyến của khách. Gửi trong body để hành trình không nằm lại trên URL và log truy cập.
 */
public record PublicTripSearchRequest(
        @NotNull(message = "Điểm đi không được để trống")
        UUID originLocationId,

        @NotNull(message = "Điểm đến không được để trống")
        UUID destinationLocationId,

        @NotNull(message = "Ngày khởi hành không được để trống")
        LocalDate departureDate
) {
}
