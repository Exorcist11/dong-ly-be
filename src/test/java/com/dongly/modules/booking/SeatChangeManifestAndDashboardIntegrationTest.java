package com.dongly.modules.booking;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.dto.ConfirmBookingRequest;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.PassengerItemRequest;
import com.dongly.modules.booking.dto.PaymentRequest;
import com.dongly.modules.booking.dto.TripManifestResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.PaymentMethod;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.service.CrmBookingQueryService;
import com.dongly.modules.booking.service.CrmBookingTransactionService;
import com.dongly.modules.booking.service.TicketService;
import com.dongly.modules.dashboard.dto.DashboardRange;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse;
import com.dongly.modules.dashboard.service.DashboardService;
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
import com.dongly.security.QrTokenService;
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

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SeatChangeManifestAndDashboardIntegrationTest {

    private static final String PHONE = "0987654321";

    @Autowired private CrmBookingTransactionService transactionService;
    @Autowired private CrmBookingQueryService queryService;
    @Autowired private TicketService ticketService;
    @Autowired private DashboardService dashboardService;
    @Autowired private QrTokenService qrTokenService;
    @Autowired private BookingRepository bookingRepository;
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
    @DisplayName("Ghế của đơn giữ chỗ quá hạn được giữ lại ngay, không phải chờ scheduler")
    void expiredHold_canBeHeldAgainImmediately() {
        UUID staleId = hold(a1);
        expire(staleId);

        assertThat(hold(a1)).isNotEqualTo(staleId);

        em.flush();
        em.clear();
        assertThat(bookingRepository.findByIdWithDetails(staleId).orElseThrow().getStatus()).isEqualTo(BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("Một lượt quét giải phóng cả đơn lẫn ghế quá hạn")
    void releaseExpiredHolds_expiresBookingAndItemsInOnePass() {
        UUID id = hold(a1);
        expire(id);

        transactionService.releaseExpiredHolds();
        em.clear();

        Booking booking = bookingRepository.findByIdWithDetails(id).orElseThrow();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(booking.getItems()).allMatch(item -> item.getStatus() == BookingItemStatus.EXPIRED);
    }

    @Test
    @DisplayName("Đổi ghế cùng giá cho đơn đã xác nhận: giữ mã vé, mã QR mang ghế mới, ghế cũ được trả")
    void changeSeat_confirmedSamePrice_reissuesQr() {
        BookingResponse booking = confirm(hold(a1), a1, firstStop, "200000.00");
        String ticketCode = booking.getItems().get(0).getTicketCode();

        BookingResponse changed = transactionService.changeSeat(
                booking.getId(), booking.getItems().get(0).getId(), a2.getId(), staff);

        var item = changed.getItems().get(0);
        assertThat(item.getSeatCode()).isEqualTo("A2");
        assertThat(item.getTicketCode()).isEqualTo(ticketCode);
        assertThat(changed.getTotalAmount()).isEqualByComparingTo("200000.00");
        assertThat(qrTokenService.parseAndVerifyQrToken(item.getQrCodeData())).containsValue("A2").doesNotContainValue("A1");
        assertThat(hold(a1)).isNotNull();
    }

    @Test
    @DisplayName("Đơn đã thanh toán không được đổi sang ghế khác giá; đơn đang giữ thì được tính lại giá")
    void changeSeat_priceDifference() {
        BookingResponse paid = confirm(hold(a1), a1, null, "200000.00");
        assertThatThrownBy(() -> transactionService.changeSeat(
                paid.getId(), paid.getItems().get(0).getId(), vip.getId(), staff))
                .isInstanceOf(BusinessRuleException.class);

        UUID heldId = hold(a2);
        UUID itemId = bookingRepository.findByIdWithDetails(heldId).orElseThrow().getItems().get(0).getId();
        BookingResponse held = transactionService.changeSeat(heldId, itemId, vip.getId(), staff);
        assertThat(held.getTotalAmount()).isEqualByComparingTo("250000.00");
        assertThat(held.getItems().get(0).getFinalPrice()).isEqualByComparingTo("250000.00");
    }

    @Test
    @DisplayName("Không đổi được sang ghế đã có người giữ")
    void changeSeat_occupiedSeat_isRejected() {
        BookingResponse booking = confirm(hold(a1), a1, null, "200000.00");
        hold(a2);

        assertThatThrownBy(() -> transactionService.changeSeat(
                booking.getId(), booking.getItems().get(0).getId(), a2.getId(), staff))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED));
    }

    @Test
    @DisplayName("Danh sách hành khách chỉ gồm vé đã xác nhận và xếp theo thứ tự điểm đón")
    void manifest_sortedByPickup_excludesHeld() {
        confirm(hold(a1), a1, secondStop, "200000.00");
        confirm(hold(a2), a2, firstStop, "200000.00");
        hold(vip);
        em.flush();
        em.clear();

        TripManifestResponse manifest = queryService.getTripManifest(trip.getId());

        assertThat(manifest.totalPassengers()).isEqualTo(2);
        assertThat(manifest.passengers()).extracting(TripManifestResponse.Passenger::seatCode).containsExactly("A2", "A1");
        assertThat(manifest.passengers()).allMatch(p -> p.ticketCode() != null && PHONE.equals(p.passengerPhone()));
    }

    @Test
    @DisplayName("Tra cứu công khai phải khớp cả số điện thoại, chấp nhận đầu số +84")
    void publicLookup_requiresFullPhone() {
        String code = confirm(hold(a1), a1, null, "200000.00").getBookingCode();
        em.flush();
        em.clear();

        assertThat(ticketService.lookupCustomerTickets(code, "+84 987 654 321")).hasSize(1);
        for (String partial : List.of("1", "654321", "+")) {
            assertThatThrownBy(() -> ticketService.lookupCustomerTickets(code, partial))
                    .isInstanceOfSatisfying(AppException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        }
    }

    @Test
    @DisplayName("Dashboard cộng đúng vé, doanh thu; ẩn doanh thu khi thiếu quyền")
    void dashboard_reflectsConfirmedBooking() {
        DashboardSummaryResponse before = dashboardService.getSummary(DashboardRange.TODAY, true);
        confirm(hold(a1), a1, null, "200000.00");
        em.flush();
        DashboardSummaryResponse after = dashboardService.getSummary(DashboardRange.TODAY, true);

        assertThat(after.ticketsSold().current().subtract(before.ticketsSold().current())).isEqualByComparingTo("1");
        assertThat(after.revenue().current().subtract(before.revenue().current())).isEqualByComparingTo("200000");
        assertThat(after.daily()).hasSize(7);
        assertThat(after.daily().get(6).date()).isEqualTo(after.toDate());
        assertThat(after.recentActivities()).isNotEmpty();

        DashboardSummaryResponse restricted = dashboardService.getSummary(DashboardRange.LAST_30_DAYS, false);
        assertThat(restricted.revenue()).isNull();
        assertThat(restricted.daily()).hasSize(30).allMatch(point -> point.revenue() == null);
    }

    private UUID hold(VehicleSeat seat) {
        UUID id = transactionService.holdSeats(HoldSeatsRequest.builder()
                .tripId(trip.getId()).seatIds(List.of(seat.getId()))
                .customerName("Nguyễn Văn A").customerPhone(PHONE).build(), staff).getBookingId();
        em.flush();
        return id;
    }

    private void expire(UUID bookingId) {
        bookingRepository.findById(bookingId).orElseThrow().setHoldExpiresAt(OffsetDateTime.now().minusMinutes(1));
        em.flush();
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
