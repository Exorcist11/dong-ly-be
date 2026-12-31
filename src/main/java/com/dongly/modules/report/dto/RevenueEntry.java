package com.dongly.modules.report.dto;

import com.dongly.modules.booking.entity.BookingChannel;
import com.dongly.modules.booking.entity.PaymentMethod;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Một dòng tiền: khoản thu, hoặc khoản hoàn khi {@code refund} là true. Số tiền luôn dương. */
public record RevenueEntry(
        OffsetDateTime time,
        boolean refund,
        String bookingCode,
        String customerName,
        String customerPhone,
        String routeName,
        OffsetDateTime departureTime,
        BookingChannel channel,
        PaymentMethod method,
        String reference,
        String staff,
        long tickets,
        BigDecimal amount
) {
    public RevenueReportResponse.Totals toTotals() {
        return refund
                ? new RevenueReportResponse.Totals(BigDecimal.ZERO, amount, amount.negate(), 0, 0)
                : new RevenueReportResponse.Totals(amount, BigDecimal.ZERO, amount, 1, tickets);
    }
}
