package com.dongly.modules.booking;

import com.dongly.common.exception.AppException;
import com.dongly.modules.booking.dto.TicketResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import com.dongly.modules.booking.entity.BookingStatus;
import com.dongly.modules.booking.entity.Customer;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.entity.TicketStatus;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.booking.service.TicketService;
import com.dongly.modules.fleet.entity.Vehicle;
import com.dongly.modules.route.entity.Route;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.security.QrTokenService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketLifecycleTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private QrTokenService qrTokenService;

    @InjectMocks
    private TicketService ticketService;

    private UUID bookingId;
    private Booking booking;
    private BookingItem item;
    private Ticket ticket;
    private Trip trip;

    @BeforeEach
    void setUp() {
        bookingId = UUID.randomUUID();

        Route route = Route.builder()
                .id(UUID.randomUUID())
                .name("Hà Nội - Thanh Hóa")
                .build();

        Vehicle vehicle = Vehicle.builder()
                .id(UUID.randomUUID())
                .plateNumber("36B-028.68")
                .build();

        trip = Trip.builder()
                .id(UUID.randomUUID())
                .code("TRP-20261015-001")
                .route(route)
                .vehicle(vehicle)
                .departureTime(OffsetDateTime.now().plusDays(2))
                .build();

        Customer customer = Customer.builder()
                .id(UUID.randomUUID())
                .fullName("Nguyễn Văn A")
                .phone("0987654321")
                .build();

        booking = Booking.builder()
                .id(bookingId)
                .bookingCode("DL-261011-0001")
                .trip(trip)
                .customer(customer)
                .channel(BookingChannel.CRM_PHONE)
                .status(BookingStatus.CONFIRMED)
                .totalAmount(BigDecimal.valueOf(250000))
                .build();

        item = BookingItem.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .trip(trip)
                .seatCode("A01")
                .passengerName("Nguyễn Văn A")
                .passengerPhone("0987654321")
                .finalPrice(BigDecimal.valueOf(250000))
                .status(BookingItemStatus.CONFIRMED)
                .build();

        booking.setItems(List.of(item));

        ticket = Ticket.builder()
                .id(UUID.randomUUID())
                .ticketCode("TK-261011-A01-1111")
                .bookingItem(item)
                .qrCodeData("signed.jwt.qr.payload")
                .status(TicketStatus.ISSUED)
                .issuedAt(OffsetDateTime.now())
                .build();
    }

    @Test
    @DisplayName("Lấy danh sách vé điện tử theo booking ID thành công")
    void getTicketsByBookingId_Success() {
        when(bookingRepository.existsById(bookingId)).thenReturn(true);
        when(ticketRepository.findByBookingId(bookingId)).thenReturn(List.of(ticket));

        List<TicketResponse> responses = ticketService.getTicketsByBookingId(bookingId);

        assertThat(responses).hasSize(1);
        TicketResponse res = responses.get(0);
        assertThat(res.getTicketCode()).isEqualTo("TK-261011-A01-1111");
        assertThat(res.getSeatCode()).isEqualTo("A01");
        assertThat(res.getStatus()).isEqualTo(TicketStatus.ISSUED);
        assertThat(res.getQrCodeData()).isEqualTo("signed.jwt.qr.payload");
    }

    @Test
    @DisplayName("Tra cứu vé điện tử chi tiết theo mã vé thành công")
    void getTicketByCode_Success() {
        when(ticketRepository.findByTicketCodeWithDetails("TK-261011-A01-1111")).thenReturn(Optional.of(ticket));

        TicketResponse res = ticketService.getTicketByCode("TK-261011-A01-1111");

        assertThat(res.getTicketCode()).isEqualTo("TK-261011-A01-1111");
        assertThat(res.getPassengerName()).isEqualTo("Nguyễn Văn A");
        assertThat(res.getPrice()).isEqualByComparingTo("250000");
    }

    @Test
    @DisplayName("Làm mới mã QR JWT khi token hết hạn tạo JWT mới")
    void refreshTicketQr_Success() {
        String newJwt = "newly.refreshed.jwt.token";
        when(ticketRepository.findByTicketCodeWithDetails("TK-261011-A01-1111")).thenReturn(Optional.of(ticket));
        when(qrTokenService.generateTicketQrToken(any(), eq("TK-261011-A01-1111"), eq("DL-261011-0001"), eq("TRP-20261015-001"), eq("A01"), any(), any()))
                .thenReturn(newJwt);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(i -> i.getArgument(0));

        TicketResponse res = ticketService.refreshTicketQr("TK-261011-A01-1111");

        assertThat(res.getQrCodeData()).isEqualTo(newJwt);
        verify(ticketRepository).save(ticket);
    }

    @Test
    @DisplayName("Chặn làm mới mã QR khi vé điện tử đã bị hủy")
    void refreshTicketQr_ThrowsException_WhenTicketCancelled() {
        ticket.setStatus(TicketStatus.CANCELLED);
        when(ticketRepository.findByTicketCodeWithDetails("TK-261011-A01-1111")).thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> ticketService.refreshTicketQr("TK-261011-A01-1111"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Vé điện tử đã bị hủy");
    }

    @Test
    @DisplayName("Khách hàng tra cứu vé thành công khi số điện thoại trùng khớp")
    void lookupCustomerTickets_Success_WhenPhoneMatches() {
        when(bookingRepository.findByBookingCode("DL-261011-0001")).thenReturn(Optional.of(booking));
        when(ticketRepository.findByBookingId(bookingId)).thenReturn(List.of(ticket));

        List<TicketResponse> responses = ticketService.lookupCustomerTickets("DL-261011-0001", "0987654321");

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getTicketCode()).isEqualTo("TK-261011-A01-1111");
    }

    @Test
    @DisplayName("Khách hàng tra cứu vé bị từ chối chống IDOR khi số điện thoại không khớp")
    void lookupCustomerTickets_Fails_WhenPhoneDoesNotMatch() {
        when(bookingRepository.findByBookingCode("DL-261011-0001")).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> ticketService.lookupCustomerTickets("DL-261011-0001", "0911111111"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Số điện thoại không khớp");
    }
}
