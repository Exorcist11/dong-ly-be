package com.dongly.modules.booking.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.dto.PublicBookingAccessRequest;
import com.dongly.modules.booking.dto.PublicBookingResponse;
import com.dongly.modules.booking.dto.PublicHoldRequest;
import com.dongly.modules.booking.dto.PublicRouteResponse;
import com.dongly.modules.booking.dto.PublicSeatMapResponse;
import com.dongly.modules.booking.dto.PublicTripResponse;
import com.dongly.modules.booking.dto.PublicTripSearchRequest;
import com.dongly.modules.booking.service.PublicBookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Public Booking", description = "API công khai cho trang đặt vé của khách, giới hạn tần suất theo IP")
@RestController
@RequestMapping("/api/v1/public")
public class PublicBookingController {

    private final PublicBookingService publicBookingService;

    public PublicBookingController(PublicBookingService publicBookingService) {
        this.publicBookingService = publicBookingService;
    }

    @Operation(summary = "Danh sách cặp điểm đi - điểm đến đang khai thác")
    @GetMapping("/routes")
    public ResponseEntity<ApiResponse<List<PublicRouteResponse>>> getRoutes() {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách tuyến thành công", publicBookingService.getRoutes()));
    }

    @Operation(summary = "Tìm chuyến đang mở bán theo điểm đi, điểm đến và ngày khởi hành")
    @PostMapping("/trips/search")
    public ResponseEntity<ApiResponse<List<PublicTripResponse>>> searchTrips(@Valid @RequestBody PublicTripSearchRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Tìm chuyến xe thành công",
                publicBookingService.searchTrips(
                        request.originLocationId(), request.destinationLocationId(), request.departureDate())));
    }

    @Operation(summary = "Sơ đồ ghế và điểm đón/trả của chuyến đang mở bán")
    @GetMapping("/trips/{tripId}/seat-map")
    public ResponseEntity<ApiResponse<PublicSeatMapResponse>> getSeatMap(@PathVariable UUID tripId) {
        return ResponseEntity.ok(ApiResponse.success("Lấy sơ đồ ghế thành công", publicBookingService.getSeatMap(tripId)));
    }

    @Operation(summary = "Giữ ghế tạm thời cho khách không cần tài khoản")
    @PostMapping("/bookings/hold")
    public ResponseEntity<ApiResponse<PublicBookingResponse>> hold(@Valid @RequestBody PublicHoldRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Giữ ghế thành công", publicBookingService.hold(request)));
    }

    @Operation(summary = "Tra cứu đơn theo mã đơn và số điện thoại")
    @PostMapping("/bookings/lookup")
    public ResponseEntity<ApiResponse<PublicBookingResponse>> lookup(@Valid @RequestBody PublicBookingAccessRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Tra cứu đơn thành công",
                publicBookingService.lookup(request.bookingCode(), request.phone())));
    }

    @Operation(summary = "Khách hủy giữ ghế của đơn đặt trực tuyến chưa thanh toán")
    @PostMapping("/bookings/cancel-hold")
    public ResponseEntity<ApiResponse<PublicBookingResponse>> cancelHold(@Valid @RequestBody PublicBookingAccessRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã hủy giữ ghế",
                publicBookingService.cancelHold(request.bookingCode(), request.phone())));
    }
}
