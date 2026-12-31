package com.dongly.modules.dashboard.service;

import com.dongly.modules.booking.repository.BookingItemRepository;
import com.dongly.modules.booking.repository.BookingRepository;
import com.dongly.modules.booking.repository.CustomerRepository;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.booking.repository.TicketRepository;
import com.dongly.modules.dashboard.dto.DashboardRange;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.ActivityItem;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.DailyPoint;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.Metric;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.Occupancy;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.TripItem;
import com.dongly.modules.dashboard.dto.DashboardSummaryResponse.VehicleTypeSeats;
import com.dongly.modules.fleet.entity.VehicleType;
import com.dongly.modules.payment.repository.PaymentAuditLogRepository;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.repository.TripRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tổng hợp số liệu dashboard. Ngày được tính theo giờ Việt Nam.
 */
@Service
public class DashboardService {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MIN_CHART_DAYS = 7;
    private static final int RECENT_ACTIVITY_LIMIT = 8;

    private final TripRepository tripRepository;
    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAuditLogRepository auditLogRepository;
    private final TicketRepository ticketRepository;
    private final CustomerRepository customerRepository;

    public DashboardService(
            TripRepository tripRepository,
            BookingRepository bookingRepository,
            BookingItemRepository bookingItemRepository,
            PaymentRepository paymentRepository,
            PaymentAuditLogRepository auditLogRepository,
            TicketRepository ticketRepository,
            CustomerRepository customerRepository
    ) {
        this.tripRepository = tripRepository;
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.ticketRepository = ticketRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary(DashboardRange range, boolean includeRevenue) {
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate today = now.atZoneSameInstant(VIETNAM).toLocalDate();
        LocalDate from = today.minusDays(range.days() - 1L);
        LocalDate previousFrom = from.minusDays(range.days());
        LocalDate chartFrom = today.minusDays(Math.max(MIN_CHART_DAYS, range.days()) - 1L);
        LocalDate loadFrom = previousFrom.isBefore(chartFrom) ? previousFrom : chartFrom;
        LocalDate tomorrow = today.plusDays(1);

        List<Trip> trips = tripRepository.findActiveTripsDepartingBetween(startOf(loadFrom), startOf(tomorrow));
        Map<LocalDate, Long> tripsByDay = trips.stream()
                .collect(Collectors.groupingBy(trip -> dayOf(trip.getDepartureTime()), Collectors.counting()));
        Map<LocalDate, Long> ticketsByDay = ticketRepository.findIssuedTimes(startOf(loadFrom), startOf(tomorrow)).stream()
                .collect(Collectors.groupingBy(DashboardService::dayOf, Collectors.counting()));
        Map<LocalDate, BigDecimal> revenueByDay = includeRevenue
                ? loadRevenueByDay(startOf(loadFrom), startOf(tomorrow))
                : null;

        List<Trip> rangeTrips = trips.stream()
                .filter(trip -> !dayOf(trip.getDepartureTime()).isBefore(from))
                .toList();
        Map<UUID, Long> soldByTrip = loadSoldSeats(rangeTrips);

        return new DashboardSummaryResponse(
                range,
                from,
                today,
                countMetric(ticketsByDay, previousFrom, from, tomorrow),
                includeRevenue
                        ? new Metric(sum(revenueByDay, from, tomorrow), sum(revenueByDay, previousFrom, from))
                        : null,
                countMetric(tripsByDay, previousFrom, from, tomorrow),
                new Metric(countCustomers(from, tomorrow), countCustomers(previousFrom, from)),
                tripRepository.countByStatus(TripStatus.DEPARTED),
                chartFrom.datesUntil(tomorrow)
                        .map(day -> new DailyPoint(
                                day,
                                ticketsByDay.getOrDefault(day, 0L),
                                includeRevenue ? revenueByDay.getOrDefault(day, BigDecimal.ZERO) : null,
                                tripsByDay.getOrDefault(day, 0L)))
                        .toList(),
                buildOccupancy(rangeTrips, soldByTrip),
                rangeTrips.stream()
                        .filter(trip -> dayOf(trip.getDepartureTime()).equals(today))
                        .map(trip -> toTripItem(trip, soldByTrip, now))
                        .toList(),
                loadRecentActivities(),
                now
        );
    }

    private Map<LocalDate, BigDecimal> loadRevenueByDay(OffsetDateTime from, OffsetDateTime to) {
        Map<LocalDate, BigDecimal> result = new HashMap<>();
        for (Object[] row : paymentRepository.findPaidAmounts(from, to)) {
            result.merge(dayOf((OffsetDateTime) row[0]), (BigDecimal) row[1], BigDecimal::add);
        }
        // Tiền hoàn trừ vào ngày hoàn, giống báo cáo doanh thu
        auditLogRepository.findRefunds(from, to).forEach(refund ->
                result.merge(dayOf(refund.getCreatedAt()), refund.getAmount().negate(), BigDecimal::add));
        return result;
    }

    private Map<UUID, Long> loadSoldSeats(List<Trip> trips) {
        if (trips.isEmpty()) {
            return Map.of();
        }
        List<UUID> tripIds = trips.stream().map(Trip::getId).toList();
        return bookingItemRepository.countConfirmedSeatsByTripIds(tripIds).stream()
                .collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));
    }

    private Occupancy buildOccupancy(List<Trip> trips, Map<UUID, Long> soldByTrip) {
        long totalSeats = 0;
        long soldSeats = 0;
        Map<VehicleType, Long> soldByType = new EnumMap<>(VehicleType.class);
        for (Trip trip : trips) {
            long sold = soldByTrip.getOrDefault(trip.getId(), 0L);
            totalSeats += trip.getVehicle().getTotalSeats();
            soldSeats += sold;
            soldByType.merge(trip.getVehicle().getVehicleType(), sold, Long::sum);
        }
        List<VehicleTypeSeats> byType = new ArrayList<>();
        soldByType.forEach((type, sold) -> byType.add(new VehicleTypeSeats(type, sold)));
        return new Occupancy(totalSeats, soldSeats, byType);
    }

    private TripItem toTripItem(Trip trip, Map<UUID, Long> soldByTrip, OffsetDateTime now) {
        boolean notDeparted = trip.getStatus() == TripStatus.SCHEDULED || trip.getStatus() == TripStatus.READY;
        return new TripItem(
                trip.getId(),
                trip.getCode(),
                trip.getDepartureTime(),
                trip.getRoute().getName(),
                trip.getVehicle().getPlateNumber(),
                trip.getVehicle().getVehicleType(),
                soldByTrip.getOrDefault(trip.getId(), 0L),
                trip.getVehicle().getTotalSeats(),
                trip.getStatus(),
                notDeparted && trip.getDepartureTime().isBefore(now)
        );
    }

    private List<ActivityItem> loadRecentActivities() {
        return bookingRepository.findRecentlyUpdated(PageRequest.of(0, RECENT_ACTIVITY_LIMIT)).stream()
                .map(booking -> new ActivityItem(
                        booking.getId(),
                        booking.getBookingCode(),
                        booking.getStatus(),
                        booking.getCustomer().getFullName(),
                        booking.getTrip().getRoute().getName(),
                        booking.getUpdatedAt()))
                .toList();
    }

    private BigDecimal countCustomers(LocalDate from, LocalDate to) {
        return BigDecimal.valueOf(customerRepository
                .countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(startOf(from), startOf(to)));
    }

    private static Metric countMetric(Map<LocalDate, Long> byDay, LocalDate previousFrom, LocalDate from, LocalDate to) {
        return new Metric(count(byDay, from, to), count(byDay, previousFrom, from));
    }

    private static BigDecimal count(Map<LocalDate, Long> byDay, LocalDate from, LocalDate to) {
        return BigDecimal.valueOf(from.datesUntil(to).mapToLong(day -> byDay.getOrDefault(day, 0L)).sum());
    }

    private static BigDecimal sum(Map<LocalDate, BigDecimal> byDay, LocalDate from, LocalDate to) {
        return from.datesUntil(to)
                .map(day -> byDay.getOrDefault(day, BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static OffsetDateTime startOf(LocalDate date) {
        return date.atStartOfDay(VIETNAM).toOffsetDateTime();
    }

    private static LocalDate dayOf(OffsetDateTime time) {
        return time.atZoneSameInstant(VIETNAM).toLocalDate();
    }
}
