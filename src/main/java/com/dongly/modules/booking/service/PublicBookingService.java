package com.dongly.modules.booking.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.BusinessRuleException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.config.PublicApiProperties;
import com.dongly.modules.booking.dto.CrmTripSearchCriteria;
import com.dongly.modules.booking.dto.HoldSeatsRequest;
import com.dongly.modules.booking.dto.PublicBookingResponse;
import com.dongly.modules.booking.dto.PublicHoldRequest;
import com.dongly.modules.booking.dto.PublicRouteResponse;
import com.dongly.modules.booking.dto.PublicSeatMapResponse;
import com.dongly.modules.booking.dto.PublicTripResponse;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.Ticket;
import com.dongly.modules.booking.repository.BookingItemRepository;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.route.entity.CommonStatus;
import com.dongly.modules.route.entity.RouteStop;
import com.dongly.modules.route.entity.RouteStopType;
import com.dongly.modules.route.repository.RouteRepository;
import com.dongly.modules.route.repository.RouteStopRepository;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.repository.TripRepository;
import com.dongly.security.CurrentUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ của trang đặt vé dành cho khách không đăng nhập: xem chuyến, giữ ghế, tra cứu và hủy giữ ghế.
 * Đơn chỉ thành vé khi nhân viên ghi nhận thanh toán; luồng này không tự xác nhận đơn.
 */
@Service
public class PublicBookingService {

    /** Tên ghi vào created_by/updated_by của đơn do khách tự tạo. */
    static final String ONLINE_ACTOR = "ONLINE";

    private static final ZoneOffset VIETNAM = ZoneOffset.ofHours(7);
    private static final int MAX_TRIPS_PER_DAY = 100;
    private static final CurrentUser ONLINE_CUSTOMER = new CurrentUser(null, ONLINE_ACTOR, null, Set.of(), Set.of());

    private final CrmBookingQueryService queryService;
    private final CrmBookingTransactionService transactionService;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final TripRepository tripRepository;
    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final TicketRepository ticketRepository;
    private final PublicApiProperties properties;
    private final ApplicationEventPublisher eventPublisher;

    public PublicBookingService(
            CrmBookingQueryService queryService,
            CrmBookingTransactionService transactionService,
            RouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            TripRepository tripRepository,
            BookingRepository bookingRepository,
            BookingItemRepository bookingItemRepository,
            TicketRepository ticketRepository,
            PublicApiProperties properties,
            ApplicationEventPublisher eventPublisher
    ) {
        this.queryService = queryService;
        this.transactionService = transactionService;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.tripRepository = tripRepository;
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.ticketRepository = ticketRepository;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<PublicRouteResponse> getRoutes() {
        return routeRepository.searchRoutes("", null, null, CommonStatus.ACTIVE, Pageable.unpaged()).stream()
                .filter(r -> r.getOriginLocation().getStatus() == CommonStatus.ACTIVE
                        && r.getDestinationLocation().getStatus() == CommonStatus.ACTIVE)
                .map(PublicRouteResponse::fromEntity)
                .distinct()
                .sorted(Comparator.comparing(PublicRouteResponse::originName)
                        .thenComparing(PublicRouteResponse::destinationName))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublicTripResponse> searchTrips(UUID originLocationId, UUID destinationLocationId, LocalDate departureDate) {
        CrmTripSearchCriteria criteria = new CrmTripSearchCriteria();
        criteria.setOriginLocationId(originLocationId);
        criteria.setDestinationLocationId(destinationLocationId);
        criteria.setDepartureDate(departureDate);
        criteria.setSize(MAX_TRIPS_PER_DAY);
        OffsetDateTime now = OffsetDateTime.now();
        return queryService.searchTrips(criteria).stream()
                .filter(trip -> trip.getDepartureTime().isAfter(now))
                .map(PublicTripResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PublicSeatMapResponse getSeatMap(UUID tripId) {
        requireOnSale(tripId);
        return PublicSeatMapResponse.from(queryService.getTripSeatMap(tripId),
                properties.maxSeatsPerBooking(), properties.holdMinutes());
    }

    /**
     * Giữ ghế cho khách. Dùng lại luồng giữ ghế của CRM (khóa chuyến, kiểm tra trùng ghế), sau đó ghi
     * thông tin hành khách, điểm đón/trả và giá cuối cùng trong cùng giao dịch.
     */
    @Transactional
    public PublicBookingResponse hold(PublicHoldRequest request) {
        if (request.passengers().size() > properties.maxSeatsPerBooking()) {
            throw new BusinessRuleException("Mỗi đơn chỉ được giữ tối đa " + properties.maxSeatsPerBooking() + " ghế");
        }
        OffsetDateTime now = OffsetDateTime.now();
        String phone = request.customerPhone().trim();
        if (bookingRepository.countActiveHoldsByPhone(phone, BookingChannel.ONLINE, now)
                >= properties.maxActiveHoldsPerPhone()) {
            throw new BusinessRuleException("Số điện thoại này đang giữ "
                    + properties.maxActiveHoldsPerPhone() + " đơn chưa thanh toán. Vui lòng hoàn tất hoặc hủy bớt trước khi giữ thêm");
        }

        Trip trip = requireOnSale(request.tripId());
        RouteStop pickup = findStop(trip, request.pickupStopId(), RouteStopType.DROPOFF, "Điểm đón");
        RouteStop dropoff = findStop(trip, request.dropoffStopId(), RouteStopType.PICKUP, "Điểm trả");
        if (pickup != null && dropoff != null && pickup.getSequence() >= dropoff.getSequence()) {
            throw new BusinessRuleException("Điểm trả phải nằm sau điểm đón trên tuyến");
        }

        try {
            UUID bookingId = transactionService.holdSeats(HoldSeatsRequest.builder()
                    .tripId(request.tripId())
                    .seatIds(request.passengers().stream().map(PublicHoldRequest.Passenger::seatId).toList())
                    .customerName(request.customerName().trim())
                    .customerPhone(phone)
                    .note(request.note())
                    .build(), ONLINE_CUSTOMER).getBookingId();

            Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElseThrow();
            applyOnlineDetails(booking, request, pickup, dropoff, now);
            Booking saved = bookingRepository.saveAndFlush(booking);
            eventPublisher.publishEvent(new OnlineBookingNoticeService.OnlineBookingHeld(saved.getBookingCode()));
            return PublicBookingResponse.from(saved, Map.of(), now);
        } catch (DataIntegrityViolationException e) {
            throw new AppException(ErrorCode.SEAT_ALREADY_RESERVED,
                    "Ghế vừa có người khác giữ. Vui lòng tải lại sơ đồ và chọn ghế khác");
        }
    }

    @Transactional(readOnly = true)
    public PublicBookingResponse lookup(String bookingCode, String phone) {
        Booking booking = findOwnedBooking(bookingCode, phone, true);
        Map<UUID, Ticket> tickets = ticketRepository.findByBookingId(booking.getId()).stream()
                .collect(Collectors.toMap(t -> t.getBookingItem().getId(), Function.identity(), (a, b) -> a));
        return PublicBookingResponse.from(booking, tickets, OffsetDateTime.now());
    }

    @Transactional
    public PublicBookingResponse cancelHold(String bookingCode, String phone) {
        Booking booking = findOwnedBooking(bookingCode, phone, false);
        if (booking.getChannel() != BookingChannel.ONLINE) {
            throw new BusinessRuleException("Đơn này do nhân viên đặt giúp, vui lòng liên hệ nhà xe để hủy");
        }
        UUID id = booking.getId();
        OffsetDateTime now = OffsetDateTime.now();
        // Cập nhật có điều kiện để không ghi đè đơn vừa được nhân viên xác nhận thanh toán
        if (bookingRepository.cancelIfHeld(id, ONLINE_ACTOR, now) == 0) {
            throw new AppException(ErrorCode.INVALID_STATUS_TRANSITION, "Đơn không còn ở trạng thái giữ chỗ nên không thể hủy");
        }
        bookingItemRepository.cancelHeldItems(id, now);
        return PublicBookingResponse.from(bookingRepository.findByIdWithDetails(id).orElseThrow(), Map.of(), now);
    }

    private void applyOnlineDetails(Booking booking, PublicHoldRequest request, RouteStop pickup, RouteStop dropoff,
                                    OffsetDateTime now) {
        Map<UUID, String> namesBySeat = request.passengers().stream().collect(Collectors.toMap(
                PublicHoldRequest.Passenger::seatId, p -> p.passengerName().trim()));
        BigDecimal pickupExtra = extraPrice(pickup);
        BigDecimal dropoffExtra = extraPrice(dropoff);
        BigDecimal total = BigDecimal.ZERO;
        for (BookingItem item : booking.getItems()) {
            item.setPassengerName(namesBySeat.get(item.getSeat().getId()));
            item.setPickupStop(pickup);
            item.setPickupExtraPrice(pickupExtra);
            item.setDropoffStop(dropoff);
            item.setDropoffExtraPrice(dropoffExtra);
            item.setFinalPrice(item.getBasePrice().add(item.getSeatExtraPrice()).add(pickupExtra).add(dropoffExtra));
            total = total.add(item.getFinalPrice());
        }
        booking.setTotalAmount(total);
        booking.setChannel(BookingChannel.ONLINE);
        booking.setBookingCode(newBookingCode(now));
        // Đặt sát giờ thì chỉ giữ đến lúc xe chạy
        OffsetDateTime holdUntil = now.plusMinutes(properties.holdMinutes());
        OffsetDateTime departure = booking.getTrip().getDepartureTime();
        booking.setHoldExpiresAt(holdUntil.isBefore(departure) ? holdUntil : departure);
    }

    private Trip requireOnSale(UUID tripId) {
        return tripRepository.findByIdWithDetails(tripId)
                .filter(t -> t.getStatus() == TripStatus.SCHEDULED || t.getStatus() == TripStatus.READY)
                .filter(t -> t.getDepartureTime().isAfter(OffsetDateTime.now()))
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Chuyến xe không tồn tại hoặc đã ngừng bán vé"));
    }

    private RouteStop findStop(Trip trip, UUID stopId, RouteStopType excludedType, String label) {
        if (stopId == null) {
            return null;
        }
        return routeStopRepository.findById(stopId)
                .filter(s -> s.getRoute().getId().equals(trip.getRoute().getId()))
                .filter(s -> s.getStatus() == CommonStatus.ACTIVE && s.getStopType() != excludedType)
                .orElseThrow(() -> new BusinessRuleException(label + " không hợp lệ với chuyến xe này"));
    }

    /** Sai mã hay sai số điện thoại đều trả cùng một lỗi để không dò được mã đơn nào có thật. */
    private Booking findOwnedBooking(String bookingCode, String phone, boolean allowPassengerPhone) {
        String cleanPhone = TicketService.normalizePhone(phone);
        return bookingRepository.findByBookingCode(bookingCode.trim().toUpperCase())
                .filter(b -> !cleanPhone.isEmpty())
                .filter(b -> cleanPhone.equals(TicketService.normalizePhone(b.getCustomer().getPhone()))
                        || allowPassengerPhone && b.getItems().stream().anyMatch(i ->
                                cleanPhone.equals(TicketService.normalizePhone(i.getPassengerPhone()))))
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy đơn khớp với mã và số điện thoại đã nhập"));
    }

    /** Mã đơn trực tuyến dài hơn mã CRM vì khách dùng nó để tự tra cứu trên trang công khai. */
    private String newBookingCode(OffsetDateTime now) {
        String prefix = "DL-" + now.withOffsetSameInstant(VIETNAM).format(DateTimeFormatter.ofPattern("yyMMdd")) + "-";
        String code;
        do {
            code = prefix + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        } while (bookingRepository.existsByBookingCode(code));
        return code;
    }

    private static BigDecimal extraPrice(RouteStop stop) {
        return stop != null && stop.getExtraPrice() != null ? stop.getExtraPrice() : BigDecimal.ZERO;
    }
}
