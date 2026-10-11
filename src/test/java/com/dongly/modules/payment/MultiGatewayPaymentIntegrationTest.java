package com.dongly.modules.payment;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.HoldSeatsResponse;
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
import com.dongly.modules.payment.adapter.vnpay.VNPayUtils;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.dto.PaymentCallbackResponse;
import com.dongly.modules.payment.dto.PaymentInitResponse;
import com.dongly.modules.payment.dto.PaymentInitiateRequest;
import com.dongly.modules.payment.dto.PaymentStatusQueryResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class MultiGatewayPaymentIntegrationTest {

    @Autowired
    private PaymentOrchestratorService paymentOrchestratorService;

    @Autowired
    private CrmBookingTransactionService bookingTransactionService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingItemRepository bookingItemRepository;

    @Autowired
    private PaymentRepository paymentRepository;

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

    @BeforeEach
    void setUp() {
        Location loc1 = locationRepository.save(Location.builder()
                .code("LOC_PAY_1_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Hà Nội")
                .province("Hà Nội")
                .status(CommonStatus.ACTIVE)
                .build());

        Location loc2 = locationRepository.save(Location.builder()
                .code("LOC_PAY_2_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Thanh Hóa")
                .province("Thanh Hóa")
                .status(CommonStatus.ACTIVE)
                .build());

        Route route = routeRepository.save(Route.builder()
                .code("RT_PAY_" + UUID.randomUUID().toString().substring(0, 5))
                .name("Hà Nội - Thanh Hóa")
                .originLocation(loc1)
                .destinationLocation(loc2)
                .status(CommonStatus.ACTIVE)
                .build());

        Vehicle vehicle = vehicleRepository.save(Vehicle.builder()
                .plateNumber("36B-" + UUID.randomUUID().toString().substring(0, 6))
                .vehicleType(VehicleType.LIMOUSINE)
                .brand("Thaco")
                .status(VehicleStatus.ACTIVE)
                .totalFloors(1)
                .totalRows(4)
                .totalColumns(3)
                .totalSeats(10)
                .build());

        seat1 = vehicleSeatRepository.save(VehicleSeat.builder()
                .vehicle(vehicle)
                .seatCode("P_A1")
                .floor(1)
                .rowIndex(1)
                .columnIndex(1)
                .seatType(SeatType.VIP)
                .extraPrice(new BigDecimal("50000.00"))
                .status(SeatStatus.ACTIVE)
                .build());

        seat2 = vehicleSeatRepository.save(VehicleSeat.builder()
                .vehicle(vehicle)
                .seatCode("P_A2")
                .floor(1)
                .rowIndex(1)
                .columnIndex(2)
                .seatType(SeatType.STANDARD)
                .extraPrice(BigDecimal.ZERO)
                .status(SeatStatus.ACTIVE)
                .build());

        Driver driver = driverRepository.save(Driver.builder()
                .code("TX_PAY_" + UUID.randomUUID().toString().substring(0, 5))
                .fullName("Trần Văn Lái")
                .phone("0977" + UUID.randomUUID().toString().substring(0, 6).replaceAll("\\D", "0"))
                .licenseNumber("GPLX_PAY_" + UUID.randomUUID().toString().substring(0, 5))
                .licenseClass("E")
                .status(DriverStatus.ACTIVE)
                .build());

        Driver assistantDriver = driverRepository.save(Driver.builder()
                .code("TX_PAY_SUB_" + UUID.randomUUID().toString().substring(0, 5))
                .fullName("Nguyễn Văn Phụ")
                .phone("0978" + UUID.randomUUID().toString().substring(0, 6).replaceAll("\\D", "0"))
                .licenseNumber("GPLX_PAY_SUB_" + UUID.randomUUID().toString().substring(0, 5))
                .licenseClass("E")
                .status(DriverStatus.ACTIVE)
                .build());

        testTrip = tripRepository.save(Trip.builder()
                .code("TRP_PAY_" + UUID.randomUUID().toString().substring(0, 5))
                .route(route)
                .vehicle(vehicle)
                .driver(driver)
                .assistantDriver(assistantDriver)
                .departureTime(OffsetDateTime.now().plusDays(3))
                .estimatedArrivalTime(OffsetDateTime.now().plusDays(3).plusHours(3))
                .basePrice(new BigDecimal("200000.00"))
                .status(TripStatus.READY)
                .build());

        staffUser = new CurrentUser(
                UUID.randomUUID(), "staff_test", "test@dongly.vn",
                Set.of("STAFF"), Set.of("BOOKING_READ", "BOOKING_MANAGE")
        );
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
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

    @Test
    @DisplayName("Khởi tạo thanh toán VNPay trực tuyến: Tạo Payment PENDING và sinh paymentUrl")
    void initiateOnlinePayment_VNPay_Success() {
        // 1. Giữ ghế trước
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912888777")
                .customerName("Khách Online")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        // 2. Khởi tạo thanh toán trực tuyến qua VNPay
        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("VNPAY")
                .idempotencyKey("IDEM-001-" + UUID.randomUUID())
                .clientIp("127.0.0.1")
                .build();

        PaymentInitResponse payRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);

        assertThat(payRes).isNotNull();
        assertThat(payRes.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payRes.getGatewayProvider()).isEqualTo("VNPAY");
        assertThat(payRes.getAmount()).isEqualByComparingTo("250000.00"); // 200k base + 50k VIP
        assertThat(payRes.getPaymentUrl()).contains("https://sandbox.vnpayment.vn");
        assertThat(payRes.getTransactionCode()).startsWith("PAY-");

        // Kiểm tra database: Bản ghi Payment đang PENDING
        Payment saved = paymentRepository.findByTransactionCode(payRes.getTransactionCode()).orElse(null);
        assertThat(saved).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @DisplayName("Idempotency: Client retry gọi lại initiate với cùng idempotencyKey trả về paymentUrl cũ")
    void initiateOnlinePayment_IdempotentRetry_ReturnsExistingPayment() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat2.getId()))
                .customerPhone("0912666555")
                .customerName("Khách Idempotent")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        String idemKey = "IDEM-RETRY-" + UUID.randomUUID();
        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("VNPAY")
                .idempotencyKey(idemKey)
                .build();

        PaymentInitResponse firstRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        PaymentInitResponse secondRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);

        assertThat(secondRes.getTransactionCode()).isEqualTo(firstRes.getTransactionCode());
        assertThat(secondRes.getPaymentUrl()).isEqualTo(firstRes.getPaymentUrl());
    }

    @Test
    @DisplayName("Luồng trọn vẹn: Khởi tạo -> Webhook VNPay thành công -> Booking CONFIRMED & Phát hành vé QR JWT")
    void fullWorkflow_VNPay_SuccessCallback_IssuesTickets() {
        // 1. Giữ ghế
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912333444")
                .customerName("Khách Hoàn Hảo")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        // 2. Khởi tạo thanh toán VNPay
        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("VNPAY")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        String txnCode = payInitRes.getTransactionCode();

        // 3. Giả lập VNPay gửi IPN Webhook thành công về
        String secretKey = properties.getGateways().getVnpay().getHashSecret();
        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_TmnCode", properties.getGateways().getVnpay().getTmnCode());
        vnpParams.put("vnp_Amount", "25000000"); // 250000 VNĐ
        vnpParams.put("vnp_TxnRef", txnCode);
        vnpParams.put("vnp_OrderInfo", "Thanh toan ve");
        vnpParams.put("vnp_ResponseCode", "00");
        vnpParams.put("vnp_TransactionStatus", "00");
        vnpParams.put("vnp_TransactionNo", "VNPTXN998877");
        vnpParams.put("vnp_BankCode", "VCB");
        vnpParams.put("vnp_PayDate", "20261011193000");

        StringBuilder query = new StringBuilder();
        String hashData = VNPayUtils.buildHashDataAndQuery(vnpParams, query);
        String secureHash = VNPayUtils.hmacSHA512(secretKey, hashData);
        vnpParams.put("vnp_SecureHash", secureHash);

        PaymentCallbackResponse callbackRes = paymentOrchestratorService.processGatewayCallback("VNPAY", vnpParams, query.toString());

        assertThat(callbackRes.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(callbackRes.getGatewayTransactionId()).isEqualTo("VNPTXN998877");

        // 4. Kiểm tra Database
        // Payment -> PAID
        Payment updatedPayment = paymentRepository.findByTransactionCode(txnCode).orElse(null);
        assertThat(updatedPayment).isNotNull();
        assertThat(updatedPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(updatedPayment.getPaidAt()).isNotNull();

        // Booking -> CONFIRMED
        Booking updatedBooking = bookingRepository.findByIdWithDetails(holdRes.getBookingId()).orElse(null);
        assertThat(updatedBooking).isNotNull();
        assertThat(updatedBooking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);

        // BookingItem -> CONFIRMED
        List<BookingItem> items = updatedBooking.getItems();
        assertThat(items.get(0).getStatus()).isEqualTo(BookingItemStatus.CONFIRMED);

        // Tickets -> Đã được phát hành với JWT QR Code có chữ ký số
        List<Ticket> tickets = ticketRepository.findAll();
        assertThat(tickets).isNotEmpty();

        Ticket issuedTicket = tickets.stream()
                .filter(t -> t.getBookingItem().getId().equals(items.get(0).getId()))
                .findFirst().orElse(null);

        assertThat(issuedTicket).isNotNull();
        assertThat(issuedTicket.getStatus()).isEqualTo(TicketStatus.ISSUED);
        assertThat(issuedTicket.getQrCodeData()).isNotEmpty();

        // Xác minh chữ ký JWT của mã QR
        boolean isQrValid = qrTokenService.isValidQrToken(issuedTicket.getQrCodeData());
        assertThat(isQrValid).isTrue();
    }

    @Test
    @DisplayName("Chống callback trùng (Idempotent Callback): Nhận IPN lần 2 không phát hành vé trùng")
    void duplicateCallback_Idempotent_DoesNotDuplicateTickets() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat2.getId()))
                .customerPhone("0912111333")
                .customerName("Khách Duplicate")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("MOCK")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        String txnCode = payInitRes.getTransactionCode();

        // Callback lần 1
        String mockSecret = properties.getGateways().getMock().getSecretKey();
        Map<String, String> mockParams = new HashMap<>();
        mockParams.put("txnCode", txnCode);
        mockParams.put("amount", "200000.00");
        mockParams.put("status", "SUCCESS");
        mockParams.put("gatewayTxnId", "MOCK-111");

        // Ký mock
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(mockSecret.getBytes(), "HmacSHA256"));
            byte[] bytes = mac.doFinal((txnCode + "|200000.00").getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            mockParams.put("signature", sb.toString());
        } catch (Exception ignored) {}

        PaymentCallbackResponse res1 = paymentOrchestratorService.processGatewayCallback("MOCK", mockParams, "raw");
        assertThat(res1.getStatus()).isEqualTo(PaymentStatus.PAID);

        int ticketCountAfterFirst = ticketRepository.findAll().size();

        // Callback lần 2 (Gateway gửi lại IPN lặp)
        PaymentCallbackResponse res2 = paymentOrchestratorService.processGatewayCallback("MOCK", mockParams, "raw");
        assertThat(res2.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(res2.getMessage()).contains("Idempotent");

        // Số lượng vé không tăng lên
        int ticketCountAfterSecond = ticketRepository.findAll().size();
        assertThat(ticketCountAfterSecond).isEqualTo(ticketCountAfterFirst);
    }

    @Test
    @DisplayName("Cảnh báo và từ chối khi phát hiện lệch số tiền (Amount tampering)")
    void callback_AmountMismatch_RejectsAndMarksFailed() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912000999")
                .customerName("Khách Hack")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("VNPAY")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        String txnCode = payInitRes.getTransactionCode();

        // Cố tình gửi số tiền 100.000 đ thay vì 250.000 đ
        String secretKey = properties.getGateways().getVnpay().getHashSecret();
        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_TmnCode", properties.getGateways().getVnpay().getTmnCode());
        vnpParams.put("vnp_Amount", "10000000"); // 100,000 đ (sai số tiền)
        vnpParams.put("vnp_TxnRef", txnCode);
        vnpParams.put("vnp_ResponseCode", "00");
        vnpParams.put("vnp_TransactionNo", "HACK_TXN");

        StringBuilder query = new StringBuilder();
        String hashData = VNPayUtils.buildHashDataAndQuery(vnpParams, query);
        String secureHash = VNPayUtils.hmacSHA512(secretKey, hashData);
        vnpParams.put("vnp_SecureHash", secureHash);

        PaymentCallbackResponse callbackRes = paymentOrchestratorService.processGatewayCallback("VNPAY", vnpParams, query.toString());

        assertThat(callbackRes.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(callbackRes.getMessage()).contains("Số tiền thanh toán không khớp");

        // Booking không được xác nhận
        Booking booking = bookingRepository.findByIdWithDetails(holdRes.getBookingId()).orElse(null);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.HELD);
    }

    @Test
    @DisplayName("Thanh toán thành công muộn khi booking đã EXPIRED: Ghi nhận đối soát hoàn tiền, KHÔNG confirm đơn hết hạn")
    void callback_LatePaymentOnExpiredBooking_MarksForManualRefund() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat2.getId()))
                .customerPhone("0912444555")
                .customerName("Khách Trễ")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("MOCK")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);
        String txnCode = payInitRes.getTransactionCode();

        // Giả lập booking bị hết hạn trước khi callback đến
        Booking booking = bookingRepository.findById(holdRes.getBookingId()).orElseThrow();
        booking.setStatus(BookingStatus.EXPIRED);
        bookingRepository.save(booking);

        // Callback báo SUCCESS đến sau
        String mockSecret = properties.getGateways().getMock().getSecretKey();
        Map<String, String> mockParams = new HashMap<>();
        mockParams.put("txnCode", txnCode);
        mockParams.put("amount", "200000.00");
        mockParams.put("status", "SUCCESS");
        mockParams.put("gatewayTxnId", "LATE-MOCK-999");

        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(mockSecret.getBytes(), "HmacSHA256"));
            byte[] bytes = mac.doFinal((txnCode + "|200000.00").getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            mockParams.put("signature", sb.toString());
        } catch (Exception ignored) {}

        PaymentCallbackResponse callbackRes = paymentOrchestratorService.processGatewayCallback("MOCK", mockParams, "raw");

        assertThat(callbackRes.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(callbackRes.getMessage()).contains("muộn khi đơn vé đã hết hạn");

        // Booking vẫn giữ trạng thái EXPIRED (không tự động confirm vì ghế có thể đã bị giải phóng)
        Booking refreshedBooking = bookingRepository.findById(holdRes.getBookingId()).orElseThrow();
        assertThat(refreshedBooking.getStatus()).isEqualTo(BookingStatus.EXPIRED);

        // Payment được ghi nhận note hoàn tiền
        Payment payment = paymentRepository.findByTransactionCode(txnCode).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getNote()).contains("hoàn tiền thủ công");
    }

    @Test
    @DisplayName("Tra cứu trạng thái giao dịch thanh toán thành công theo paymentId")
    void getPaymentStatus_Success() {
        HoldSeatsRequest holdReq = HoldSeatsRequest.builder()
                .tripId(testTrip.getId())
                .seatIds(List.of(seat1.getId()))
                .customerPhone("0912777888")
                .customerName("Khách Query")
                .build();
        HoldSeatsResponse holdRes = bookingTransactionService.holdSeats(holdReq, staffUser);

        PaymentInitiateRequest payReq = PaymentInitiateRequest.builder()
                .bookingId(holdRes.getBookingId())
                .gatewayProvider("MOCK")
                .build();
        PaymentInitResponse payInitRes = paymentOrchestratorService.initiateOnlinePayment(payReq, staffUser);

        PaymentStatusQueryResponse statusRes = paymentOrchestratorService.queryAndSyncPaymentStatus(payInitRes.getPaymentId());

        assertThat(statusRes).isNotNull();
        assertThat(statusRes.getTransactionCode()).isEqualTo(payInitRes.getTransactionCode());
        assertThat(statusRes.getGatewayProvider()).isEqualTo("MOCK");
        assertThat(statusRes.getStatus()).isNotNull();
    }
}
