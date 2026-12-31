package com.dongly.modules.booking;

import com.dongly.modules.booking.dto.TicketCheckInRequest;
import com.dongly.modules.booking.dto.TicketCheckInResponse;
import com.dongly.modules.booking.dto.TicketCheckInResponse.Result;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.booking.service.TicketCheckInService;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.dto.ConfirmBookingRequest;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.PassengerItemRequest;
import com.dongly.modules.booking.dto.PaymentRequest;
import com.dongly.modules.booking.dto.TripManifestResponse;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.booking.service.CrmBookingQueryService;
import com.dongly.modules.booking.service.CrmBookingTransactionService;
import com.dongly.modules.fleet.entity.Driver;
import com.dongly.modules.fleet.entity.DriverStatus;
import com.dongly.modules.fleet.entity.SeatStatus;
import com.dongly.modules.fleet.entity.SeatType;
import com.dongly.modules.fleet.entity.Vehicle;
import com.dongly.modules.fleet.entity.VehicleSeat;
import com.dongly.modules.fleet.entity.VehicleStatus;
import com.dongly.modules.fleet.entity.VehicleType;
import com.dongly.modules.route.entity.CommonStatus;
import com.dongly.modules.route.entity.Location;
import com.dongly.modules.route.entity.Route;
import com.dongly.modules.route.entity.RouteStop;
import com.dongly.modules.route.entity.StopPoint;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.security.CurrentUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TicketCheckInIntegrationTest {

    private static final String PHONE = "0987654321";

    @Autowired private CrmBookingTransactionService transactionService;
    @Autowired private CrmBookingQueryService queryService;
    @Autowired private TicketCheckInService checkInService;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;

    private final CurrentUser staff = new CurrentUser(UUID.randomUUID(), "staff_a", "a@dongly.vn", Set.of("STAFF"), Set.of());

    private Trip trip;
    private VehicleSeat a1;
    private VehicleSeat a2;
    private VehicleSeat vip;
    private RouteStop firstStop;
    private RouteStop secondStop;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Location origin = save(Location.builder().code("O" + suffix).name("Thanh Hóa").province("Thanh Hóa").status(CommonStatus.ACTIVE).build());
        Location destination = save(Location.builder().code("D" + suffix).name("Hà Nội").province("Hà Nội").status(CommonStatus.ACTIVE).build());
        Route route = save(Route.builder().code("R" + suffix).name("Thanh Hóa - Hà Nội")
                .originLocation(origin).destinationLocation(destination).status(CommonStatus.ACTIVE).build());
        firstStop = saveStop(route, origin, "Big C " + suffix, 1);
        secondStop = saveStop(route, origin, "Cầu Hạc " + suffix, 2);
        Vehicle vehicle = save(Vehicle.builder().plateNumber("36B-" + suffix).vehicleType(VehicleType.LIMOUSINE).brand("Thaco")
                .status(VehicleStatus.ACTIVE).totalFloors(1).totalRows(5).totalColumns(3).totalSeats(10).build());
        a1 = saveSeat(vehicle, "A1", 1, BigDecimal.ZERO);
        a2 = saveSeat(vehicle, "A2", 2, BigDecimal.ZERO);
        vip = saveSeat(vehicle, "V1", 3, new BigDecimal("50000.00"));
        trip = save(Trip.builder().code("T" + suffix).route(route).vehicle(vehicle)
                .driver(saveDriver("1" + suffix)).assistantDriver(saveDriver("2" + suffix))
                .departureTime(OffsetDateTime.now().plusHours(1))
                .estimatedArrivalTime(OffsetDateTime.now().plusHours(4))
                .basePrice(new BigDecimal("200000.00")).status(TripStatus.READY).build());
        em.flush();
    }

    @Test
    @DisplayName("Quét QR hợp lệ: khách được xác nhận lên xe, danh sách hành khách cập nhật, quét lại báo đã lên xe")
    void scanQr_checksInOnce() {
        Ticket ticket = issue(a1);

        TicketCheckInResponse first = scan(trip, ticket.getQrCodeData());
        TicketCheckInResponse second = scan(trip, ticket.getQrCodeData());

        assertThat(first.result()).isEqualTo(Result.ACCEPTED);
        assertThat(first.checkedInBy()).isEqualTo("staff_a");
        assertThat(first.ticket().getSeatCode()).isEqualTo("A1");
        assertThat(first.ticket().getQrCodeData()).isNull();
        assertThat(second.result()).isEqualTo(Result.ALREADY_CHECKED_IN);
        TripManifestResponse.Passenger passenger = queryService.getTripManifest(trip.getId()).passengers().get(0);
        assertThat(passenger.ticketStatus()).isEqualTo(TicketStatus.CHECKED_IN);
        assertThat(passenger.checkedInAt()).isNotNull();
    }

    @Test
    @DisplayName("QR sửa đổi hoặc chỉ chứa mã vé trần đều bị từ chối")
    void forgedQr_isRejected() {
        Ticket ticket = issue(a1);
        String[] parts = ticket.getQrCodeData().split("\\.");
        String tampered = parts[0] + "." + parts[1] + "." + new StringBuilder(parts[2]).reverse();

        for (String qr : List.of(tampered, ticket.getTicketCode(), "https://example.com")) {
            assertThatThrownBy(() -> scan(trip, qr)).isInstanceOf(AppException.class)
                    .hasMessageContaining("Mã QR không phải vé");
        }
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ISSUED);
    }

    @Test
    @DisplayName("Vé của chuyến khác không được nhận")
    void otherTrip_isReported() {
        Ticket ticket = issue(a1);
        Trip other = saveTrip(OffsetDateTime.now().plusHours(2), TripStatus.READY);

        assertThat(scan(other, ticket.getQrCodeData()).result()).isEqualTo(Result.WRONG_TRIP);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ISSUED);
    }

    @Test
    @DisplayName("Vé đã hủy không được lên xe")
    void cancelledTicket_isReported() {
        Ticket ticket = issue(a1);
        transactionService.cancelBooking(ticket.getBookingItem().getBooking().getId(), "Khách báo hủy", staff);
        em.flush();

        assertThat(scan(trip, ticket.getQrCodeData()).result()).isEqualTo(Result.CANCELLED);
    }

    @Test
    @DisplayName("Không soát vé khi còn quá sớm, chuyến đã kết thúc hoặc đã hủy")
    void closedTrips_areRejected() {
        String qr = issue(a1).getQrCodeData();
        List<Trip> closed = List.of(
                saveTrip(OffsetDateTime.now().plusHours(13), TripStatus.READY),
                saveTrip(OffsetDateTime.now().minusHours(25), TripStatus.DEPARTED),
                saveTrip(OffsetDateTime.now(), TripStatus.COMPLETED),
                saveTrip(OffsetDateTime.now(), TripStatus.CANCELLED));

        for (Trip trip : closed) {
            assertThatThrownBy(() -> scan(trip, qr)).isInstanceOf(BusinessRuleException.class);
        }
    }

    @Test
    @DisplayName("Khách đã lên xe thì không hủy được đơn; hoàn tác xong thì hủy được")
    void checkedInBooking_cannotBeCancelledUntilUndone() {
        Ticket ticket = issue(a1);
        UUID bookingId = ticket.getBookingItem().getBooking().getId();
        checkInService.checkIn(new TicketCheckInRequest(trip.getId(), null, ticket.getTicketCode()), staff);

        assertThatThrownBy(() -> transactionService.cancelBooking(bookingId, "Hoàn tiền", staff))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("đã lên xe");

        checkInService.undo(ticket.getTicketCode(), staff);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ISSUED);
        assertThat(ticket.getCheckedInAt()).isNull();
        assertThatThrownBy(() -> checkInService.undo(ticket.getTicketCode(), staff)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @WithMockUser(authorities = "BOOKING_READ")
    @DisplayName("Không có quyền TICKET_CHECK_IN thì không soát và không hoàn tác được")
    void withoutPermission_isForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/crm/tickets/check-in").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"" + trip.getId() + "\",\"ticketCode\":\"TK-1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/crm/tickets/TK-1/undo-check-in")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "TICKET_CHECK_IN")
    @DisplayName("Phải gửi đúng một trong hai: mã QR hoặc mã vé; phụ xe xem được danh sách hành khách")
    void requestNeedsExactlyOneCode() throws Exception {
        for (String codes : List.of("", ",\"qrCode\":\"x\",\"ticketCode\":\"y\"")) {
            mockMvc.perform(post("/api/v1/crm/tickets/check-in").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"tripId\":\"" + trip.getId() + "\"" + codes + "}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(get("/api/v1/crm/bookings/trips/" + trip.getId() + "/manifest")).andExpect(status().isOk());
    }

    private TicketCheckInResponse scan(Trip onTrip, String qr) {
        return checkInService.checkIn(new TicketCheckInRequest(onTrip.getId(), qr, null), staff);
    }

    private Ticket issue(VehicleSeat seat) {
        String code = confirm(hold(seat), seat, firstStop, "200000.00").getItems().get(0).getTicketCode();
        return ticketRepository.findByTicketCode(code).orElseThrow();
    }

    private Trip saveTrip(OffsetDateTime departure, TripStatus status) {
        return save(Trip.builder().code("X" + UUID.randomUUID().toString().substring(0, 8))
                .route(trip.getRoute()).vehicle(trip.getVehicle()).driver(trip.getDriver())
                .assistantDriver(trip.getAssistantDriver()).departureTime(departure)
                .estimatedArrivalTime(departure.plusHours(3)).basePrice(trip.getBasePrice()).status(status).build());
    }

    private UUID hold(VehicleSeat seat) {
        UUID id = transactionService.holdSeats(HoldSeatsRequest.builder()
                .tripId(trip.getId()).seatIds(List.of(seat.getId()))
                .customerName("Nguyễn Văn A").customerPhone(PHONE).build(), staff).getBookingId();
        em.flush();
        return id;
    }

    private BookingResponse confirm(UUID bookingId, VehicleSeat seat, RouteStop pickup, String amount) {
        BookingResponse response = transactionService.confirmBooking(bookingId, ConfirmBookingRequest.builder()
                .customerName("Nguyễn Văn A").customerPhone(PHONE)
                .passengers(List.of(PassengerItemRequest.builder().seatId(seat.getId()).passengerName("Khách " + seat.getSeatCode())
                        .pickupStopId(pickup != null ? pickup.getId() : null).build()))
                .payment(PaymentRequest.builder().method(PaymentMethod.CASH).amount(new BigDecimal(amount)).build())
                .build(), staff);
        em.flush();
        return response;
    }

    private RouteStop saveStop(Route route, Location location, String name, int sequence) {
        StopPoint point = save(StopPoint.builder().code("SP" + UUID.randomUUID().toString().substring(0, 8))
                .name(name).address("Địa chỉ " + name).location(location).status(CommonStatus.ACTIVE).build());
        return save(RouteStop.builder().route(route).stopPoint(point).sequence(sequence).build());
    }

    private VehicleSeat saveSeat(Vehicle vehicle, String code, int column, BigDecimal extra) {
        return save(VehicleSeat.builder().vehicle(vehicle).seatCode(code).floor(1).rowIndex(1).columnIndex(column)
                .seatType(SeatType.STANDARD).extraPrice(extra).status(SeatStatus.ACTIVE).build());
    }

    private Driver saveDriver(String suffix) {
        return save(Driver.builder().code("DR" + suffix).fullName("Tài xế " + suffix)
                .phone("09" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .licenseNumber("LN" + suffix).licenseClass("E").status(DriverStatus.ACTIVE)
                .build());
    }

    private <T> T save(T entity) {
        em.persist(entity);
        return entity;
    }
}
