package com.dongly.modules.report.service;

import com.dongly.modules.booking.repository.BookingItemRepository;
import com.dongly.modules.report.dto.TripProfitReportResponse;
import com.dongly.modules.report.dto.TripProfitReportResponse.CategoryTotal;
import com.dongly.modules.report.dto.TripProfitReportResponse.Group;
import com.dongly.modules.report.dto.TripProfitReportResponse.Totals;
import com.dongly.modules.report.dto.TripProfitReportResponse.TripRow;
import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripExpense;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.repository.TripExpenseRepository;
import com.dongly.modules.trip.repository.TripRepository;
import com.dongly.modules.trip.service.TripRevenueReader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Báo cáo lãi lỗ từng chuyến theo ngày xe chạy. */
@Service
@RequiredArgsConstructor
public class TripProfitReportService {

    private final TripRepository tripRepository;
    private final TripExpenseRepository expenseRepository;
    private final BookingItemRepository bookingItemRepository;
    private final TripRevenueReader revenueReader;
    private final TripProfitWorkbookWriter workbookWriter;

    @Transactional(readOnly = true)
    public TripProfitReportResponse getReport(LocalDate from, LocalDate to, boolean includeRevenue) {
        ReportPeriod period = new ReportPeriod(from, to);
        List<TripRow> rows = loadRows(period, includeRevenue);
        return new TripProfitReportResponse(
                from,
                to,
                sum(rows, includeRevenue),
                rows.stream().filter(TripRow::missingExpenses).count(),
                byCategory(rows),
                group(rows, TripRow::routeName, includeRevenue),
                group(rows, TripRow::plateNumber, includeRevenue),
                rows);
    }

    @Transactional(readOnly = true)
    public byte[] exportWorkbook(LocalDate from, LocalDate to, boolean includeRevenue) {
        return workbookWriter.write(getReport(from, to, includeRevenue), includeRevenue);
    }

    private List<TripRow> loadRows(ReportPeriod period, boolean includeRevenue) {
        List<Trip> trips = tripRepository.findAllDepartingBetween(period.start(), period.end());
        if (trips.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = trips.stream().map(Trip::getId).toList();
        Map<UUID, List<TripExpense>> expenses = expenseRepository.findByTripIdIn(ids).stream()
                .collect(Collectors.groupingBy(expense -> expense.getTrip().getId()));
        Map<UUID, BigDecimal> revenue = revenueReader.netByTrip(ids);
        Map<UUID, Long> tickets = new HashMap<>();
        bookingItemRepository.countConfirmedSeatsByTripIds(ids)
                .forEach(row -> tickets.put((UUID) row[0], (Long) row[1]));

        OffsetDateTime now = OffsetDateTime.now();
        List<TripRow> rows = new ArrayList<>();
        for (Trip trip : trips) {
            List<TripExpense> lines = expenses.get(trip.getId());
            BigDecimal net = revenue.getOrDefault(trip.getId(), BigDecimal.ZERO);
            boolean cancelled = trip.getStatus() == TripStatus.CANCELLED;
            // Chuyến hủy vẫn phải hiện nếu đã tốn tiền hoặc còn giữ tiền vé của khách
            if (cancelled && lines == null && net.signum() == 0) {
                continue;
            }
            Map<ExpenseCategory, BigDecimal> byCategory = new EnumMap<>(ExpenseCategory.class);
            if (lines != null) {
                lines.forEach(line -> byCategory.put(line.getCategory(), line.getAmount()));
            }
            BigDecimal spent = lines == null
                    ? null
                    : byCategory.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            rows.add(new TripRow(
                    trip.getId(),
                    trip.getCode(),
                    trip.getDepartureTime(),
                    trip.getRoute().getName(),
                    trip.getVehicle().getPlateNumber(),
                    trip.getDriver().getFullName(),
                    trip.getStatus(),
                    tickets.getOrDefault(trip.getId(), 0L),
                    includeRevenue ? net : null,
                    spent,
                    includeRevenue && spent != null ? net.subtract(spent) : null,
                    lines == null && !cancelled && trip.getDepartureTime().isBefore(now),
                    byCategory));
        }
        return rows;
    }

    private static Totals sum(List<TripRow> rows, boolean includeRevenue) {
        BigDecimal revenue = total(rows, TripRow::revenue);
        BigDecimal expenses = total(rows, TripRow::expenses);
        return new Totals(rows.size(), rows.stream().mapToLong(TripRow::tickets).sum(),
                includeRevenue ? revenue : null, expenses, includeRevenue ? revenue.subtract(expenses) : null);
    }

    private static List<CategoryTotal> byCategory(List<TripRow> rows) {
        return Arrays.stream(ExpenseCategory.values())
                .map(category -> new CategoryTotal(category, total(rows, row -> row.byCategory().get(category))))
                .filter(item -> item.amount().signum() > 0)
                .toList();
    }

    private static List<Group> group(List<TripRow> rows, Function<TripRow, String> label, boolean includeRevenue) {
        Comparator<Group> order = includeRevenue
                ? Comparator.comparing((Group g) -> g.totals().profit()).reversed()
                : Comparator.comparing((Group g) -> g.totals().expenses()).reversed();
        return rows.stream().collect(Collectors.groupingBy(label)).entrySet().stream()
                .map(e -> new Group(e.getKey(), sum(e.getValue(), includeRevenue)))
                .sorted(order.thenComparing(Group::label))
                .toList();
    }

    private static BigDecimal total(List<TripRow> rows, Function<TripRow, BigDecimal> amount) {
        return rows.stream().map(amount).filter(value -> value != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
