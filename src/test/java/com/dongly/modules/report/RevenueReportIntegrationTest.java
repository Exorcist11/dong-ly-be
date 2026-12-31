package com.dongly.modules.report;

import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.dashboard.dto.DashboardRange;
import com.dongly.modules.dashboard.service.DashboardService;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.modules.report.dto.RevenueReportResponse;
import com.dongly.modules.report.service.RevenueReportService;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import com.dongly.common.exception.AppException;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RevenueReportIntegrationTest {

    private static final String PHONE = "0987654321";

    @Autowired private CrmBookingTransactionService transactionService;
    @Autowired private MockMvc mockMvc;
    @Autowired private RevenueReportService reportService;
    @Autowired private DashboardService dashboardService;
    @Autowired private CounterAndRefundPaymentService refundService;
    @Autowired private PaymentRepository paymentRepository;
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

    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    @Test
    @DisplayName("Tiền thu tính vào ngày thu, tiền hoàn một phần trừ vào ngày hoàn; dashboard khớp báo cáo")
    void refund_isSubtractedOnRefundDay() {
        BigDecimal dashboardBefore = dashboardService.getSummary(DashboardRange.TODAY, true).revenue().current();
        BookingResponse booking = confirm(hold(a1), a1, firstStop, "200000.00");
        confirm(hold(a2), a2, firstStop, "200000.00");
        Payment payment = paymentRepository.findByBookingIdOrderByCreatedAtDesc(booking.getId()).get(0);
        payment.setPaidAt(payment.getPaidAt().minusDays(1));
        transactionService.cancelBooking(booking.getId(), "Khách hủy", staff);
        refundService.recordManualRefund(ManualRefundRequest.builder().bookingId(booking.getId())
                .refundAmount(new BigDecimal("150000")).reason("Hoàn 75%").build(), staff);
        em.flush();

        RevenueReportResponse.Totals yesterday = routeTotals(today.minusDays(1), today.minusDays(1));
        assertThat(yesterday.collected()).isEqualByComparingTo("200000");
        assertThat(yesterday.net()).isEqualByComparingTo("200000");
        assertThat(yesterday.tickets()).isEqualTo(1);

        RevenueReportResponse.Totals now = routeTotals(today, today);
        assertThat(now.collected()).isEqualByComparingTo("200000");
        assertThat(now.refunded()).isEqualByComparingTo("150000");
        assertThat(now.net()).isEqualByComparingTo("50000");

        assertThat(routeTotals(today.minusDays(1), today).net()).isEqualByComparingTo("250000");
        assertThat(dashboardService.getSummary(DashboardRange.TODAY, true).revenue().current().subtract(dashboardBefore))
                .isEqualByComparingTo("50000");
    }

    @Test
    @DisplayName("Các bảng con cộng lại bằng tổng; đủ mọi ngày trong kỳ")
    void groups_addUpToTotals() {
        confirm(hold(a1), a1, firstStop, "200000.00");
        RevenueReportResponse report = reportService.getReport(today.minusDays(6), today);

        assertThat(report.daily()).hasSize(7);
        for (List<RevenueReportResponse.Row> rows : List.of(report.daily(), report.byRoute(), report.byMethod(),
                report.byChannel(), report.byStaff())) {
            assertThat(rows.stream().map(r -> r.totals().net()).reduce(BigDecimal.ZERO, BigDecimal::add))
                    .isEqualByComparingTo(report.totals().net());
        }
    }

    @Test
    @DisplayName("File Excel mở được, có giao dịch và tên khách luôn là chữ, không thành công thức")
    void workbook_containsTransactions() throws Exception {
        BookingResponse booking = confirm(hold(a1), a1, firstStop, "200000.00");
        em.createQuery("UPDATE Customer c SET c.fullName = '=1+1' WHERE c.phone = :phone").setParameter("phone", PHONE).executeUpdate();
        em.clear();

        byte[] file = reportService.exportWorkbook(today, today);

        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(file))) {
            assertThat(workbook.getSheets().map(s -> s.getName())).containsExactly("Tổng hợp", "Theo ngày", "Giao dịch");
            var row = workbook.findSheet("Giao dịch").orElseThrow().read().stream()
                    .filter(r -> booking.getBookingCode().equals(r.getCellText(2))).findFirst().orElseThrow();
            assertThat(row.getCellText(1)).isEqualTo("Thu");
            assertThat(row.getCellAsString(3)).contains("=1+1");
            assertThat(row.getCell(3).getFormula()).isNull();
            assertThat(row.getCellAsNumber(12).orElseThrow()).isEqualByComparingTo("200000");
        }
    }

    @Test
    @DisplayName("Từ chối kỳ báo cáo ngược hoặc dài hơn 366 ngày")
    void invalidRange_isRejected() {
        assertThatThrownBy(() -> reportService.getReport(today, today.minusDays(1))).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> reportService.getReport(today.minusDays(366), today)).isInstanceOf(AppException.class);
        assertThat(reportService.getReport(today.minusDays(365), today).daily()).hasSize(366);
    }

    @Test
    @WithMockUser(authorities = "PAYMENT_READ")
    @DisplayName("Thiếu tham số ngày trả 400")
    void missingDate_isBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/reports/revenue?from=" + today)).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "BOOKING_READ")
    @DisplayName("Thiếu quyền PAYMENT_READ thì không xem và không tải được")
    void withoutPaymentRead_isForbidden() throws Exception {
        for (String path : List.of("", "/export")) {
            mockMvc.perform(get("/api/v1/reports/revenue" + path + "?from=" + today + "&to=" + today))
                    .andExpect(status().isForbidden());
        }
    }

    private RevenueReportResponse.Totals routeTotals(LocalDate from, LocalDate to) {
        return reportService.getReport(from, to).byRoute().stream()
                .filter(row -> row.label().equals(trip.getRoute().getName())).findFirst().orElseThrow().totals();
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
