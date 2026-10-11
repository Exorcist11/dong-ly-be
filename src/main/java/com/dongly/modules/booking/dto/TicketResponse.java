package com.dongly.modules.booking.dto;

import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Thông tin chi tiết vé điện tử và mã QR")
public class TicketResponse {

    @Schema(description = "ID bản ghi vé")
    private UUID id;

    @Schema(description = "Mã vé điện tử", example = "TK-261011-A01-ABCD")
    private String ticketCode;

    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @Schema(description = "Mã đơn đặt vé", example = "DL-261011-0001")
    private String bookingCode;

    @Schema(description = "Mã ghế", example = "A01")
    private String seatCode;

    @Schema(description = "Họ tên hành khách")
    private String passengerName;

    @Schema(description = "Số điện thoại hành khách")
    private String passengerPhone;

    @Schema(description = "Tên điểm đón")
    private String pickupStopName;

    @Schema(description = "Tên điểm trả")
    private String dropoffStopName;

    @Schema(description = "Giá vé")
    private BigDecimal price;

    @Schema(description = "Trạng thái vé")
    private TicketStatus status;

    @Schema(description = "Chuỗi JWT ký số mã QR của vé")
    private String qrCodeData;

    @Schema(description = "Thời điểm phát hành vé")
    private OffsetDateTime issuedAt;

    @Schema(description = "Thời điểm soát vé lên xe")
    private OffsetDateTime checkedInAt;

    // Thông tin chuyến xe
    @Schema(description = "Mã chuyến xe")
    private String tripCode;

    @Schema(description = "Tên tuyến đường")
    private String routeName;

    @Schema(description = "Biển số xe")
    private String vehiclePlateNumber;

    @Schema(description = "Thời gian xuất bến")
    private OffsetDateTime departureTime;

    public static TicketResponse fromEntity(Ticket ticket) {
        if (ticket == null) return null;

        TicketResponseBuilder builder = TicketResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .status(ticket.getStatus())
                .qrCodeData(ticket.getQrCodeData())
                .issuedAt(ticket.getIssuedAt())
                .checkedInAt(ticket.getCheckedInAt());

        if (ticket.getBookingItem() != null) {
            var item = ticket.getBookingItem();
            builder.seatCode(item.getSeatCode())
                    .passengerName(item.getPassengerName())
                    .passengerPhone(item.getPassengerPhone())
                    .price(item.getFinalPrice());

            if (item.getPickupStop() != null && item.getPickupStop().getStopPoint() != null) {
                builder.pickupStopName(item.getPickupStop().getStopPoint().getName());
            }

            if (item.getDropoffStop() != null && item.getDropoffStop().getStopPoint() != null) {
                builder.dropoffStopName(item.getDropoffStop().getStopPoint().getName());
            }

            if (item.getBooking() != null) {
                builder.bookingId(item.getBooking().getId())
                        .bookingCode(item.getBooking().getBookingCode());
            }

            if (item.getTrip() != null) {
                var trip = item.getTrip();
                builder.tripCode(trip.getCode())
                        .departureTime(trip.getDepartureTime());

                if (trip.getRoute() != null) {
                    builder.routeName(trip.getRoute().getName());
                }
                if (trip.getVehicle() != null) {
                    builder.vehiclePlateNumber(trip.getVehicle().getPlateNumber());
                }
            }
        }

        return builder.build();
    }
}
