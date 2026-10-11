package com.dongly.modules.booking.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.dto.TicketResponse;
import com.dongly.modules.booking.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "CRM Tickets", description = "Các endpoint tra cứu và quản lý vòng đời vé điện tử phục vụ CRM")
@RestController
@RequestMapping("/api/v1/crm/tickets")
public class CrmTicketController {

    private final TicketService ticketService;

    public CrmTicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Operation(summary = "Tra cứu vé điện tử chi tiết theo mã vé (Yêu cầu quyền BOOKING_READ)")
    @GetMapping("/{ticketCode}")
    @PreAuthorize("hasAuthority('BOOKING_READ')")
    public ResponseEntity<ApiResponse<TicketResponse>> getTicketByCode(@PathVariable String ticketCode) {
        TicketResponse response = ticketService.getTicketByCode(ticketCode);
        return ResponseEntity.ok(ApiResponse.success("Tra cứu thông tin vé điện tử thành công", response));
    }

    @Operation(summary = "Làm mới mã JWT QR khi token hết hạn hoặc tái cấp (Yêu cầu quyền BOOKING_MANAGE)")
    @PostMapping("/{ticketCode}/refresh-qr")
    @PreAuthorize("hasAuthority('BOOKING_MANAGE')")
    public ResponseEntity<ApiResponse<TicketResponse>> refreshTicketQr(@PathVariable String ticketCode) {
        TicketResponse response = ticketService.refreshTicketQr(ticketCode);
        return ResponseEntity.ok(ApiResponse.success("Làm mới mã QR vé điện tử thành công", response));
    }
}
