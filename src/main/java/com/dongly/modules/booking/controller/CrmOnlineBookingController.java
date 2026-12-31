package com.dongly.modules.booking.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.dto.OnlineBookingNotice;
import com.dongly.modules.booking.service.OnlineBookingNoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@Tag(name = "CRM Online Bookings", description = "Thông báo đơn khách tự đặt trên web")
@RestController
@RequestMapping("/api/v1/crm/online-bookings")
@PreAuthorize("hasAuthority('BOOKING_READ')")
@RequiredArgsConstructor
public class CrmOnlineBookingController {

    private final OnlineBookingNoticeService noticeService;

    @Operation(summary = "Đơn khách đặt trên web trong 24 giờ qua, mới nhất trước (Yêu cầu quyền BOOKING_READ)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<OnlineBookingNotice>>> getRecent() {
        return ResponseEntity.ok(ApiResponse.success("Lấy đơn đặt trên web thành công", noticeService.findRecent()));
    }

    @Operation(summary = "Kênh SSE báo có đơn mới, không kèm dữ liệu đơn (Yêu cầu quyền BOOKING_READ)")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream() {
        return ResponseEntity.ok()
                // nginx mặc định gom dữ liệu lại rồi mới gửi, phải tắt thì thông báo mới tới ngay
                .header("X-Accel-Buffering", "no")
                .body(noticeService.subscribe());
    }
}
