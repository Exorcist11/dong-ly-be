package com.dongly.modules.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ChangeSeatRequest(
        @NotNull(message = "Ghế mới không được để trống")
        UUID newSeatId
) {}
