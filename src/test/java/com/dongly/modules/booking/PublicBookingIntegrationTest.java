package com.dongly.modules.booking;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.dto.PublicBookingResponse;
import com.dongly.modules.booking.dto.PublicHoldRequest;
import com.dongly.modules.booking.dto.PublicSeatMapResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Customer;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.service.PublicBookingService;
import com.dongly.modules.fleet.entity.Driver;
import com.dongly.modules.fleet.entity.DriverStatus;
import com.dongly.modules.fleet.entity.SeatStatus;
import com.dongly.modules.fleet.entity.SeatType;
import com.dongly.modules.fleet.entity.Vehicle;
import com.dongly.modules.fleet.entity.VehicleSeat;
import com.dongly.modules.fleet.entity.VehicleStatus;
import com.dongly.modules.fleet.entity.VehicleType;
import com.dongly.modules.payment.dto.CounterPaymentRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.modules.route.entity.CommonStatus;
import com.dongly.modules.route.entity.Location;
import com.dongly.modules.route.entity.Route;
import com.dongly.modules.route.entity.RouteStop;
import com.dongly.modules.route.entity.RouteStopType;
import com.dongly.modules.route.entity.StopPoint;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.security.CurrentUser;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PublicBookingIntegrationTest {

    private static final String PHONE = "0987654321";

    @Autowired private PublicBookingService service;
    @Autowired private CounterAndRefundPaymentService counterPaymentService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private EntityManager em;
    @Autowired private MockMvc mockMvc;

    private UUID originId;
    private UUID destinationId;
    private Trip trip;
    private VehicleSeat a1;
    private VehicleSeat a2;
    private VehicleSeat vip;
    private RouteStop pickup;
    private RouteStop dropoff;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Location origin = save(Location.builder().code("O" + suffix).name("Thanh Hóa").province("Thanh Hóa").status(CommonStatus.ACTIVE).build());
        Location destination = save(Location.builder().code("D" + suffix).name("Hà Nội").province("Hà Nội").status(CommonStatus.ACTIVE).build());
        originId = origin.getId();
        destinationId = destination.getId();
        Route route = save(Route.builder().code("R" + suffix).name("Thanh Hóa - Hà Nội")
                .originLocation(origin).destinationLocation(destination).status(CommonStatus.ACTIVE).build());
        pickup = saveStop(route, origin, "Big C " + suffix, 1, RouteStopType.PICKUP, "20000.00");
        dropoff = saveStop(route, destination, "Mỹ Đình " + suffix, 2, RouteStopType.DROPOFF, "10000.00");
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
    @DisplayName("Khách xem tuyến, chuyến và sơ đồ ghế không cần đăng nhập, không thấy thông tin nội bộ")
    void browsing_isPublicAndHidesInternalData() throws Exception {
        hold(PHONE, a1);

        mockMvc.perform(get("/api/v1/public/routes")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.originLocationId == '" + originId + "')]").exists());
        mockMvc.perform(post("/api/v1/public/trips/search").contentType(MediaType.APPLICATION_JSON).content("""
                        {"originLocationId":"%s","destinationLocationId":"%s","departureDate":"%s"}
                        """.formatted(originId, destinationId,
                        trip.getDepartureTime().withOffsetSameInstant(ZoneOffset.ofHours(7)).toLocalDate())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].availableSeats").value(9))
                .andExpect(jsonPath("$.data[0].vehiclePlateNumber").doesNotExist())
                .andExpect(jsonPath("$.data[0].heldSeats").doesNotExist());
        mockMvc.perform(get("/api/v1/public/trips/{id}/seat-map", trip.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.seats[0].available").value(false))
                .andExpect(jsonPath("$.data.seats[0].occupancyStatus").doesNotExist())
                .andExpect(jsonPath("$.data.vehiclePlateNumber").doesNotExist());

        // API nội bộ vẫn phải đăng nhập
        mockMvc.perform(get("/api/v1/crm/bookings/trips/{id}/seat-map", trip.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Tìm chuyến thiếu điều kiện hoặc sai ngày bị từ chối")
    void searchTrips_rejectsInvalidBody() throws Exception {
        for (String body : List.of("{}", """
                {"originLocationId":"%s","destinationLocationId":"%s","departureDate":"hom-nay"}
                """.formatted(originId, destinationId))) {
            mockMvc.perform(post("/api/v1/public/trips/search").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("Chuyến đã hủy hoặc đã xuất bến không mở được sơ đồ ghế và không giữ được ghế")
    void closedTrip_isNotSellable() {
        trip.setStatus(TripStatus.CANCELLED);
        em.flush();
        assertError(() -> service.getSeatMap(trip.getId()), ErrorCode.RESOURCE_NOT_FOUND);

        trip.setStatus(TripStatus.READY);
        trip.setDepartureTime(OffsetDateTime.now().minusMinutes(1));
        em.flush();
        assertError(() -> hold(PHONE, a1), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("Giữ ghế tính giá tại backend gồm phụ phí ghế và điểm đón/trả, ghi nhận kênh ONLINE")
    void hold_pricesOnServerAndMarksOnlineChannel() {
        PublicBookingResponse held = hold(PHONE, a1, vip);

        // (200.000 + 30.000) + (200.000 + 50.000 + 30.000)
        assertThat(held.totalAmount()).isEqualByComparingTo("510000");
        assertThat(held.status()).isEqualTo(BookingStatus.HELD);
        assertThat(held.cancellable()).isTrue();
        assertThat(held.vehiclePlateNumber()).isNull();
        assertThat(held.items()).extracting(PublicBookingResponse.Item::passengerName)
                .containsExactly("Khách A1", "Khách V1");
        Booking saved = bookingRepository.findByBookingCode(held.bookingCode()).orElseThrow();
        assertThat(saved.getChannel()).isEqualTo(BookingChannel.ONLINE);
        assertThat(saved.getCreatedBy()).isEqualTo("ONLINE");
    }

    @Test
    @DisplayName("Đơn trực tuyến được giữ 30 phút, đặt sát giờ thì chỉ giữ đến lúc khởi hành")
    void hold_lasts30MinutesButNeverPastDeparture() {
        OffsetDateTime before = OffsetDateTime.now();
        assertThat(hold(PHONE, a1).holdExpiresAt())
                .isBetween(before.plusMinutes(30), OffsetDateTime.now().plusMinutes(30));
        assertThat(service.getSeatMap(trip.getId()).holdMinutes()).isEqualTo(30);

        OffsetDateTime departure = OffsetDateTime.now().plusMinutes(12);
        trip.setDepartureTime(departure);
        em.flush();
        assertThat(hold(PHONE, a2).holdExpiresAt()).isEqualTo(departure);
    }

    @Test
    @DisplayName("Không lộ tên đã lưu của khách khi người khác đặt bằng số điện thoại của họ")
    void hold_doesNotLeakExistingCustomerName() throws Exception {
        em.persist(Customer.builder().phone(PHONE).fullName("Tên Bí Mật").build());
        em.flush();

        mockMvc.perform(post("/api/v1/public/bookings/hold").contentType(MediaType.APPLICATION_JSON).content("""
                        {"tripId":"%s","customerName":"Người Lạ","customerPhone":"%s",
                         "passengers":[{"seatId":"%s","passengerName":"Người Lạ"}]}
                        """.formatted(trip.getId(), PHONE, a1.getId())))
                .andExpect(status().isCreated())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                        .contains("Người Lạ").doesNotContain("Tên Bí Mật"));
        assertThat(em.createQuery("SELECT c.fullName FROM Customer c WHERE c.phone = :p", String.class)
                .setParameter("p", PHONE).getSingleResult()).isEqualTo("Tên Bí Mật");
    }

    @Test
    @DisplayName("Chặn ghế đã có người giữ, quá số ghế mỗi đơn, quá số đơn mỗi số điện thoại và điểm dừng sai")
    void hold_rejectsAbuseAndInvalidInput() {
        hold(PHONE, a1);
        assertError(() -> hold("0911111111", a1), ErrorCode.SEAT_ALREADY_RESERVED);
        assertThatThrownBy(() -> hold("0911111111", a2, a2, a2, a2, a2, a2)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.hold(request("0911111111", dropoff.getId(), null, a2)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Điểm đón");

        hold(PHONE, a2);
        assertThatThrownBy(() -> hold(PHONE, vip)).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đang giữ");
    }

    @Test
    @DisplayName("Tra cứu cần đúng cả mã đơn lẫn số điện thoại, hai trường hợp sai trả cùng một lỗi")
    void lookup_requiresCodeAndPhone() {
        String code = hold(PHONE, a1).bookingCode();
        em.clear();

        assertThat(service.lookup(" " + code.toLowerCase() + " ", "+84 987 654 321").status()).isEqualTo(BookingStatus.HELD);
        String wrongPhone = messageOf(() -> service.lookup(code, "0911111111"));
        String wrongCode = messageOf(() -> service.lookup("DL-000000-FFFFFF", PHONE));
        assertThat(wrongPhone).isEqualTo(wrongCode);
        assertError(() -> service.lookup(code, "4321"), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("Đơn quá hạn hiển thị là EXPIRED dù scheduler chưa chạy và không còn hủy được")
    void expiredHold_isShownAsExpired() {
        String code = hold(PHONE, a1).bookingCode();
        bookingRepository.findByBookingCode(code).orElseThrow().setHoldExpiresAt(OffsetDateTime.now().minusMinutes(1));
        em.flush();
        em.clear();

        PublicBookingResponse found = service.lookup(code, PHONE);
        assertThat(found.status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(found.cancellable()).isFalse();
        assertError(() -> service.cancelHold(code, PHONE), ErrorCode.INVALID_STATUS_TRANSITION);
    }

    @Test
    @DisplayName("Khách hủy giữ ghế thì ghế mở bán lại ngay")
    void cancelHold_releasesSeat() {
        String code = hold(PHONE, a1).bookingCode();
        em.clear();
        assertError(() -> service.cancelHold(code, "0911111111"), ErrorCode.RESOURCE_NOT_FOUND);

        assertThat(service.cancelHold(code, PHONE).status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(seat("A1").available()).isTrue();
        assertThat(hold("0911111111", a1).status()).isEqualTo(BookingStatus.HELD);
    }

    @Test
    @DisplayName("Nhân viên thu tiền đơn trực tuyến thì khách tra cứu thấy vé và mã QR, không tự hủy được nữa")
    void staffPayment_turnsOnlineHoldIntoTicket() {
        String code = hold(PHONE, a1).bookingCode();
        UUID id = bookingRepository.findByBookingCode(code).orElseThrow().getId();
        CounterPaymentRequest payment = new CounterPaymentRequest();
        payment.setBookingId(id);
        counterPaymentService.processCounterPayment(payment,
                new CurrentUser(UUID.randomUUID(), "staff_a", "a@dongly.vn", Set.of("STAFF"), Set.of()));
        em.flush();
        em.clear();

        PublicBookingResponse found = service.lookup(code, PHONE);
        assertThat(found.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(found.totalAmount()).isEqualByComparingTo("230000");
        assertThat(found.vehiclePlateNumber()).isNotBlank();
        assertThat(found.items().get(0).ticketCode()).startsWith("TK-");
        assertThat(found.items().get(0).qrCodeData()).isNotBlank();
        assertError(() -> service.cancelHold(code, PHONE), ErrorCode.INVALID_STATUS_TRANSITION);
    }

    private PublicBookingResponse hold(String phone, VehicleSeat... seats) {
        PublicBookingResponse response = service.hold(request(phone, pickup.getId(), dropoff.getId(), seats));
        em.flush();
        return response;
    }

    private PublicHoldRequest request(String phone, UUID pickupId, UUID dropoffId, VehicleSeat... seats) {
        List<PublicHoldRequest.Passenger> passengers = Arrays.stream(seats)
                .map(s -> new PublicHoldRequest.Passenger(s.getId(), "Khách " + s.getSeatCode())).toList();
        return new PublicHoldRequest(trip.getId(), "Nguyễn Văn A", phone, passengers, pickupId, dropoffId, null);
    }

    private PublicSeatMapResponse.Seat seat(String code) {
        return service.getSeatMap(trip.getId()).seats().stream().filter(s -> s.seatCode().equals(code)).findFirst().orElseThrow();
    }

    private static void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    private static String messageOf(ThrowingCallable call) {
        return org.assertj.core.api.Assertions.catchThrowable(call).getMessage();
    }

    private RouteStop saveStop(Route route, Location location, String name, int sequence, RouteStopType type, String extra) {
        StopPoint point = save(StopPoint.builder().code("SP" + UUID.randomUUID().toString().substring(0, 8))
                .name(name).address("Địa chỉ " + name).location(location).status(CommonStatus.ACTIVE).build());
        return save(RouteStop.builder().route(route).stopPoint(point).sequence(sequence)
                .stopType(type).extraPrice(new BigDecimal(extra)).build());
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
