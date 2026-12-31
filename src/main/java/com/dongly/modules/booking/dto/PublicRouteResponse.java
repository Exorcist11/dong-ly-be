package com.dongly.modules.booking.dto;

import com.dongly.modules.route.entity.Route;

import java.util.UUID;

/**
 * Cặp điểm đi - điểm đến đang khai thác, dùng cho ô chọn tuyến trên trang đặt vé.
 */
public record PublicRouteResponse(
        UUID originLocationId,
        String originName,
        UUID destinationLocationId,
        String destinationName
) {
    public static PublicRouteResponse fromEntity(Route route) {
        return new PublicRouteResponse(
                route.getOriginLocation().getId(), route.getOriginLocation().getName(),
                route.getDestinationLocation().getId(), route.getDestinationLocation().getName());
    }
}
