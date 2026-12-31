package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.Ticket;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Kết quả soát vé")
public record TicketCheckInResponse(
        Result result,
        @Schema(description = "Người đã soát vé này")
        String checkedInBy,
        TicketResponse ticket
) {
    public enum Result {
        ACCEPTED,           // Vừa xác nhận lên xe
        ALREADY_CHECKED_IN, // Vé đã được soát trước đó
        WRONG_TRIP,         // Vé của chuyến khác
        CANCELLED           // Vé đã hủy
    }

    public static TicketCheckInResponse of(Result result, Ticket ticket) {
        TicketResponse response = TicketResponse.fromEntity(ticket);
        response.setQrCodeData(null);
        return new TicketCheckInResponse(result, ticket.getCheckedInBy(), response);
    }
}
