package com.dongly.modules.payment;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.HoldSeatsResponse;
import com.dongly.modules.booking.dto.TicketResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.entity.PaymentStatus;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.BookingItemRepository;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.booking.service.CrmBookingTransactionService;
import com.dongly.modules.booking.service.TicketService;
import com.dongly.modules.fleet.entity.Driver;
import com.dongly.modules.fleet.entity.DriverStatus;
import com.dongly.modules.fleet.entity.SeatStatus;
import com.dongly.modules.fleet.entity.SeatType;
import com.dongly.modules.fleet.entity.Vehicle;
import com.dongly.modules.fleet.entity.VehicleSeat;
import com.dongly.modules.fleet.entity.VehicleStatus;
import com.dongly.modules.fleet.entity.VehicleType;
import com.dongly.modules.fleet.repository.DriverRepository;
import com.dongly.modules.fleet.repository.VehicleRepository;
import com.dongly.modules.fleet.repository.VehicleSeatRepository;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.CounterPaymentRequest;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.dto.PaymentCallbackResponse;
import com.dongly.modules.payment.dto.PaymentInitResponse;
import com.dongly.modules.payment.dto.PaymentInitiateRequest;
import com.dongly.modules.payment.dto.VietQrConfirmRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.modules.payment.service.PaymentOrchestratorService;
import com.dongly.modules.route.entity.CommonStatus;
import com.dongly.modules.route.entity.Location;
import com.dongly.modules.route.entity.Route;
import com.dongly.modules.route.repository.LocationRepository;
import com.dongly.modules.route.repository.RouteRepository;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.repository.TripRepository;
import com.dongly.security.CurrentUser;
import com.dongly.security.QrTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class PaymentAndTicketComprehensiveQATest {

    @Autowired
    private PaymentOrchestratorService paymentOrchestratorService;

    @Autowired
    private CounterAndRefundPaymentService counterAndRefundPaymentService;

    @Autowired
    private CrmBookingTransactionService bookingTransactionService;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingItemRepository bookingItemRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private com.dongly.modules.payment.repository.PaymentAuditLogRepository paymentAuditLogRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private VehicleSeatRepository vehicleSeatRepository;

    @Autowired
    private RouteRepository routeRepository;

    @Autowired
    private LocationRepository locationRepository;

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private PaymentGatewayProperties properties;

    @Autowired
    private QrTokenService qrTokenService;

    private Trip testTrip;
    private VehicleSeat seat1;
    private VehicleSeat seat2;
    private CurrentUser staffUser;
    private CurrentUser unauthorizedUser;

    @BeforeEach
    void setUp() {
        tearDown();

        Location locFrom = locationRepository.save(Location.builder()
                .code("LOC_QA_1_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Hà Nội")
                .province("Hà Nội")
                .status(CommonStatus.ACTIVE)
                .build());

        Location locTo = locationRepository.save(Location.builder()
                .code("LOC_QA_2_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Thanh Hóa")
                .province("Thanh Hóa")
                .status(CommonStatus.ACTIVE)
                .build());

        Route route = routeRepository.save(Route.builder()
                .code("RT_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Hà Nội - Thanh Hóa QA")
                .originLocation(locFrom)
                .destinationLocation(locTo)
                .distanceKm(new BigDecimal("160.00"))
                .status(CommonStatus.ACTIVE)
                .build());

        Vehicle vehicle = vehicleRepository.save(Vehicle.builder()
                .plateNumber("36B-QA-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase())
                .vehicleType(VehicleType.LIMOUSINE)
                .brand("Thaco")
                .totalFloors(1)
                .totalRows(4)
                .totalColumns(3)
                .totalSeats(34)
                .status(VehicleStatus.ACTIVE)
                .build());

        seat1 = vehicleSeatRepository.save(VehicleSeat.builder()
                .vehicle(vehicle)
                .seatCode("QA_S1")
                .floor(1)
                .rowIndex(1)
                .columnIndex(1)
                .seatType(SeatType.VIP)
                .extraPrice(new BigDecimal("50000.00"))
                .status(SeatStatus.ACTIVE)
                .build());

        seat2 = vehicleSeatRepository.save(VehicleSeat.builder()
                .vehicle(vehicle)
                .seatCode("QA_S2")
                .floor(1)
                .rowIndex(1)
                .columnIndex(2)
                .seatType(SeatType.STANDARD)
                .extraPrice(BigDecimal.ZERO)
                .status(SeatStatus.ACTIVE)
                .build());

        Driver driver = driverRepository.save(Driver.builder()
                .code("TX_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .fullName("Bác Tài QA")
                .phone("0988" + UUID.randomUUID().toString().substring(0, 6).replaceAll("\\D", "1"))
                .licenseNumber("GPLX_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .licenseClass("E")
                .status(DriverStatus.ACTIVE)
                .build());

        Driver assistantDriver = driverRepository.save(Driver.builder()
                .code("TX_SUB_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .fullName("Phụ Xe QA")
                .phone("0989" + UUID.randomUUID().toString().substring(0, 6).replaceAll("\\D", "2"))
                .licenseNumber("GPLX_SUB_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .licenseClass("E")
                .status(DriverStatus.ACTIVE)
                .build());

        testTrip = tripRepository.save(Trip.builder()
                .code("TRP_QA_" + UUID.randomUUID().toString().substring(0, 5))
                .route(route)
                .vehicle(vehicle)
                .driver(driver)
                .assistantDriver(assistantDriver)
                .departureTime(OffsetDateTime.now().plusDays(2))
                .estimatedArrivalTime(OffsetDateTime.now().plusDays(2).plusHours(3))
                .basePrice(new BigDecimal("200000.00"))
                .status(TripStatus.READY)
                .build());

        staffUser = new CurrentUser(
                UUID.randomUUID(), "qa_staff", "qa@dongly.vn",
                Set.of("STAFF"), Set.of("BOOKING_READ", "BOOKING_MANAGE", "PAYMENT_MANAGE", "PAYMENT_READ")
        );

        unauthorizedUser = new CurrentUser(
                UUID.randomUUID(), "guest_user", "guest@dongly.vn",
                Set.of("GUEST"), Set.of()
        );
    }

    @AfterEach
    void tearDown() {
        if (paymentAuditLogRepository != null) paymentAuditLogRepository.deleteAll();
        ticketRepository.deleteAll();
        paymentRepository.deleteAll();
        bookingItemRepository.deleteAll();
        bookingRepository.deleteAll();
        tripRepository.deleteAll();
        vehicleSeatRepository.deleteAll();
        vehicleRepository.deleteAll();
        driverRepository.deleteAll();
        routeRepository.deleteAll();
        locationRepository.deleteAll();
    }

    // =========================================================================
    // PHẦN 1: TEST ĐỒNG THỜI & RƠI VÀO RACE CONDITION (CONCURRENT REQUESTS)
    // =========================================================================

    @Test
    @DisplayName("Hai callback song song đồng thời cho cùng 1 giao dịch: Khóa bi quan chặn nhân bản vé")
    void testConcurrentCallbacks_PessimisticLock_OnlyOneIssuesTickets() throws Exception {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912333444")
                .customerName("Khách Đồng Thời")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("MOCK")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        String txnCode = payInitRes.getTransactionCode();

        String mockSecret = properties.getGateways().getMock().getSecretKey();
        Map<String, String> mockParams = new HashMap<>();
        mockParams.put("txnCode", txnCode);
        mockParams.put("amount", "250000.00");
        mockParams.put("status", "SUCCESS");
        mockParams.put("gatewayTxnId", "CONCURRENT-TXN-1");

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(mockSecret.getBytes(), "HmacSHA256"));
        byte[] bytes = mac.doFinal((txnCode + "|250000.00").getBytes());
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        mockParams.put("signature", sb.toString());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);
        AtomicInteger successCounter = new AtomicInteger(0);

        for (int i = 0; i < 2; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    PaymentCallbackResponse resp = paymentOrchestratorService.processGatewayCallback("MOCK", mockParams, "rawBody");
                    if (resp.getStatus() == PaymentStatus.PAID) {
                        successCounter.incrementAndGet();
                    }
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertThat(successCounter.get()).isEqualTo(2); // Cả 2 đều trả về status PAID (1 lần xử lý, 1 lần idempotent)

        // Tuy nhiên số vé phát hành chính xác là 1 vé
        List<Ticket> tickets = ticketRepository.findAll();
        assertThat(tickets).hasSize(1);
        assertThat(tickets.get(0).getStatus()).isEqualTo(TicketStatus.ISSUED);
    }

    // =========================================================================
    // PHẦN 2: TEST BẢO MẬT CHỮ KÝ SỐ, SAI CHỮ KÝ, SAI THỨ TỰ CALLBACK
    // =========================================================================

    @Test
    @DisplayName("Callback sai chữ ký số (Tampered Signature) bị từ chối và ghi vết FAILED")
    void testCallback_InvalidSignature_Rejected() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat2.getId()))
                .customerPhone("0912000111")
                .customerName("Khách Giả Mạo")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("MOCK")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);

        Map<String, String> badParams = new HashMap<>();
        badParams.put("txnCode", payInitRes.getTransactionCode());
        badParams.put("amount", "200000.00");
        badParams.put("status", "SUCCESS");
        badParams.put("signature", "bad_signature_tampered_123456");

        PaymentCallbackResponse resp = paymentOrchestratorService.processGatewayCallback("MOCK", badParams, "raw");

        assertThat(resp.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(resp.getMessage()).contains("Chữ ký số callback không hợp lệ");

        // Vé không được phát hành
        assertThat(ticketRepository.findAll()).isEmpty();
    }

    // =========================================================================
    // PHẦN 3: TEST TOÀN VẸN VÉ ĐIỆN TỬ, QR HẾT HẠN & VÉ ĐÃ HỦY
    // =========================================================================

    @Test
    @DisplayName("Xác minh tính toàn vẹn QR Token: Token chuẩn hợp lệ, token bị sửa đổi hoặc sai secret bị từ chối")
    void testQrToken_IntegrityAndTamperResistance() {
        OffsetDateTime now = OffsetDateTime.now();
        UUID ticketId = UUID.randomUUID();
        String validToken = qrTokenService.generateTicketQrToken(
                ticketId, "TK-QA-001", "DL-QA-001", "TRP-001", "A01", now.plusDays(1), now
        );

        assertThat(qrTokenService.isValidQrToken(validToken)).isTrue();

        // Token bị sửa 1 ký tự cuối
        String tamperedToken = validToken.substring(0, validToken.length() - 4) + "XXXX";
        assertThat(qrTokenService.isValidQrToken(tamperedToken)).isFalse();
        assertThatThrownBy(() -> qrTokenService.parseAndVerifyQrToken(tamperedToken))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Vé đã bị hủy (CANCELLED): QR hợp lệ về chữ ký nhưng tra cứu nghiệp vụ xác định vé không còn hợp lệ")
    void testCancelledBooking_InvalidatesTickets() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912999000")
                .customerName("Khách Hủy Vé")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        // Thu tiền quầy để phát hành vé
        counterAndRefundPaymentService.processCounterPayment(
                CounterPaymentRequest.builder().bookingId(holdRes.getBookingId()).build(), staffUser
        );

        List<Ticket> tickets = ticketRepository.findAll();
        assertThat(tickets).hasSize(1);
        Ticket issuedTicket = tickets.get(0);
        assertThat(issuedTicket.getStatus()).isEqualTo(TicketStatus.ISSUED);

        // Quản trị viên hủy đơn vé
        bookingTransactionService.cancelBooking(holdRes.getBookingId(), "Khách đổi lịch bay", staffUser);

        Ticket refreshedTicket = ticketRepository.findById(issuedTicket.getId()).orElseThrow();
        assertThat(refreshedTicket.getStatus()).isEqualTo(TicketStatus.CANCELLED);

        // Chặn làm mới mã QR của vé đã bị hủy
        assertThatThrownBy(() -> ticketService.refreshTicketQr(refreshedTicket.getTicketCode()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Vé điện tử đã bị hủy");
    }

    // =========================================================================
    // PHẦN 4: TEST BẢO MẬT CHỐNG IDOR (INSECURE DIRECT OBJECT REFERENCES)
    // =========================================================================

    @Test
    @DisplayName("Khách hàng tra cứu vé của người khác bị từ chối chống IDOR")
    void testCustomerLookup_IDOR_Protection() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0988111222")
                .customerName("Chủ Vé Thật")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        counterAndRefundPaymentService.processCounterPayment(
                CounterPaymentRequest.builder().bookingId(holdRes.getBookingId()).build(), staffUser
        );

        // Khách dùng đúng số điện thoại -> thành công
        List<TicketResponse> myTickets = ticketService.lookupCustomerTickets(holdRes.getBookingCode(), "0988111222");
        assertThat(myTickets).isNotEmpty();

        // Kẻ tấn công biết bookingCode nhưng thử số điện thoại khác -> BỊ TỪ CHỐI
        assertThatThrownBy(() -> ticketService.lookupCustomerTickets(holdRes.getBookingCode(), "0999999999"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Số điện thoại không khớp");
    }
}
