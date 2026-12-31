package com.dongly.modules.report.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.payment.entity.PaymentAuditLog;
import com.dongly.modules.payment.repository.PaymentAuditLogRepository;
import com.dongly.modules.report.dto.RevenueEntry;
import com.dongly.modules.report.dto.RevenueReportResponse;
import com.dongly.modules.report.dto.RevenueReportResponse.Row;
import com.dongly.modules.report.dto.RevenueReportResponse.Totals;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Báo cáo doanh thu theo dòng tiền thực thu và thực hoàn. */
@Service
@RequiredArgsConstructor
public class RevenueReportService {

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_DAYS = 366;

    private final PaymentRepository paymentRepository;
    private final PaymentAuditLogRepository auditLogRepository;
    private final RevenueWorkbookWriter workbookWriter;

    @Transactional(readOnly = true)
    public RevenueReportResponse getReport(LocalDate from, LocalDate to) {
        return summarize(from, to, loadEntries(from, to));
    }

    @Transactional(readOnly = true)
    public byte[] exportWorkbook(LocalDate from, LocalDate to) {
        List<RevenueEntry> entries = loadEntries(from, to);
        return workbookWriter.write(summarize(from, to, entries), entries);
    }

    private List<RevenueEntry> loadEntries(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mỗi báo cáo tối đa " + MAX_DAYS + " ngày");
        }
        OffsetDateTime start = from.atStartOfDay(VIETNAM).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(VIETNAM).toOffsetDateTime();

        Map<UUID, Long> tickets = new HashMap<>();
        paymentRepository.countSeatsOfCollected(start, end).forEach(row -> tickets.put((UUID) row[0], (Long) row[1]));

        List<RevenueEntry> entries = new ArrayList<>();
        for (Payment payment : paymentRepository.findCollected(start, end)) {
            entries.add(entry(payment.getPaidAt(), false, payment, payment.getTransactionCode(),
                    payment.getReceivedBy(), tickets.getOrDefault(payment.getId(), 0L), payment.getAmount()));
        }
        for (PaymentAuditLog refund : auditLogRepository.findRefunds(start, end)) {
            entries.add(entry(refund.getCreatedAt(), true, refund.getPayment(), refund.getReferenceCode(),
                    refund.getPerformedBy(), 0, refund.getAmount()));
        }
        entries.sort(Comparator.comparing(RevenueEntry::time));
        return entries;
    }

    private static RevenueEntry entry(OffsetDateTime time, boolean refund, Payment payment, String reference,
                                      String staff, long tickets, BigDecimal amount) {
        Booking booking = payment.getBooking();
        return new RevenueEntry(time, refund, booking.getBookingCode(), booking.getCustomer().getFullName(),
                booking.getCustomer().getPhone(), booking.getTrip().getRoute().getName(),
                booking.getTrip().getDepartureTime(), booking.getChannel(), payment.getPaymentMethod(), reference,
                staff, tickets, amount);
    }

    private static RevenueReportResponse summarize(LocalDate from, LocalDate to, List<RevenueEntry> entries) {
        Map<String, Totals> daily = new LinkedHashMap<>();
        from.datesUntil(to.plusDays(1)).forEach(day -> daily.put(day.toString(), Totals.ZERO));
        entries.forEach(e -> daily.merge(
                e.time().atZoneSameInstant(VIETNAM).toLocalDate().toString(), e.toTotals(), Totals::plus));

        return new RevenueReportResponse(
                from,
                to,
                entries.stream().map(RevenueEntry::toTotals).reduce(Totals.ZERO, Totals::plus),
                daily.entrySet().stream().map(e -> new Row(e.getKey(), e.getValue())).toList(),
                group(entries, RevenueEntry::routeName),
                group(entries, e -> e.method().name()),
                group(entries, e -> e.channel().name()),
                group(entries, e -> e.staff() == null || e.staff().isBlank() ? "SYSTEM" : e.staff()));
    }

    private static List<Row> group(List<RevenueEntry> entries, Function<RevenueEntry, String> label) {
        Map<String, Totals> groups = new HashMap<>();
        entries.forEach(e -> groups.merge(label.apply(e), e.toTotals(), Totals::plus));
        return groups.entrySet().stream()
                .map(e -> new Row(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing((Row row) -> row.totals().net()).reversed().thenComparing(Row::label))
                .toList();
    }
}
