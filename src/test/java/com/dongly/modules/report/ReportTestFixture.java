package com.dongly.modules.report;

import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.dto.ConfirmBookingRequest;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.PassengerItemRequest;
import com.dongly.modules.booking.dto.PaymentRequest;
import com.dongly.modules.booking.entity.PaymentMethod;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dựng sẵn một chuyến có ba ghế để các test báo cáo bán vé, thu tiền và hoàn tiền. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
abstract class ReportTestFixture {

    protected static final String PHONE = "0987654321";

    @Autowired protected CrmBookingTransactionService transactionService;
    @Autowired protected MockMvc mockMvc;
    @Autowired protected EntityManager em;

    protected final CurrentUser staff = new CurrentUser(UUID.randomUUID(), "staff_a", "a@dongly.vn", Set.of("STAFF"), Set.of());

    protected Trip trip;
    protected VehicleSeat a1;
    protected VehicleSeat a2;
    protected VehicleSeat vip;
    protected RouteStop firstStop;
    protected RouteStop secondStop;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Location origin = save(Location.builder().code("O" + suffix).name("Thanh Hóa").province("Thanh Hóa").status(CommonStatus.ACTIVE).build());
        Location destination = save(Location.builder().code("D" + suffix).name("Hà Nội").province("Hà Nội").status(CommonStatus.ACTIVE).build());
        Route route = save(Route.builder().code("R" + suffix).name("Tuyến " + suffix)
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

    protected final LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    protected UUID hold(VehicleSeat seat) {
        UUID id = transactionService.holdSeats(HoldSeatsRequest.builder()
                .tripId(trip.getId()).seatIds(List.of(seat.getId()))
                .customerName("Nguyễn Văn A").customerPhone(PHONE).build(), staff).getBookingId();
        em.flush();
        return id;
    }

    protected BookingResponse confirm(UUID bookingId, VehicleSeat seat, RouteStop pickup, String amount) {
        BookingResponse response = transactionService.confirmBooking(bookingId, ConfirmBookingRequest.builder()
                .customerName("Nguyễn Văn A").customerPhone(PHONE)
                .passengers(List.of(PassengerItemRequest.builder().seatId(seat.getId()).passengerName("Khách " + seat.getSeatCode())
                        .pickupStopId(pickup != null ? pickup.getId() : null).build()))
                .payment(PaymentRequest.builder().method(PaymentMethod.CASH).amount(new BigDecimal(amount)).build())
                .build(), staff);
        em.flush();
        return response;
    }

    protected RouteStop saveStop(Route route, Location location, String name, int sequence) {
        StopPoint point = save(StopPoint.builder().code("SP" + UUID.randomUUID().toString().substring(0, 8))
                .name(name).address("Địa chỉ " + name).location(location).status(CommonStatus.ACTIVE).build());
        return save(RouteStop.builder().route(route).stopPoint(point).sequence(sequence).build());
    }

    protected VehicleSeat saveSeat(Vehicle vehicle, String code, int column, BigDecimal extra) {
        return save(VehicleSeat.builder().vehicle(vehicle).seatCode(code).floor(1).rowIndex(1).columnIndex(column)
                .seatType(SeatType.STANDARD).extraPrice(extra).status(SeatStatus.ACTIVE).build());
    }

    protected Driver saveDriver(String suffix) {
        return save(Driver.builder().code("DR" + suffix).fullName("Tài xế " + suffix)
                .phone("09" + String.format("%08d", Math.abs(suffix.hashCode()) % 100_000_000))
                .licenseNumber("LN" + suffix).licenseClass("E").status(DriverStatus.ACTIVE)
                .build());
    }

    protected <T> T save(T entity) {
        em.persist(entity);
        return entity;
    }
}
