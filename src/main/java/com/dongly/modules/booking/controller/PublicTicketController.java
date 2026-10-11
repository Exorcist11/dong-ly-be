package com.dongly.modules.booking.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.modules.booking.dto.TicketResponse;
import com.dongly.modules.booking.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Public Tickets", description = "Các endpoint tra cứu vé điện tử công khai cho khách hàng")
@RestController
@RequestMapping("/api/v1/public/tickets")
public class PublicTicketController {

    private final TicketService ticketService;

    public PublicTicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Operation(summary = "Tra cứu vé điện tử công khai theo mã đơn và số điện thoại (Bảo vệ chống IDOR)")
    @GetMapping("/lookup")
    public ResponseEntity<ApiResponse<List<TicketResponse>>> lookupTickets(
            @RequestParam String bookingCode,
            @RequestParam String phone
    ) {
        List<TicketResponse> tickets = ticketService.lookupCustomerTickets(bookingCode, phone);
        return ResponseEntity.ok(ApiResponse.success("Tra cứu vé điện tử thành công", tickets));
    }
}
