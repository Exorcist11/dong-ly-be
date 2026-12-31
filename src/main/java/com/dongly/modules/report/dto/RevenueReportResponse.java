package com.dongly.modules.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Báo cáo doanh thu. Tiền thu tính theo ngày thu, tiền hoàn trừ vào ngày hoàn (giờ Việt Nam)")
public record RevenueReportResponse(
        LocalDate from,
        LocalDate to,
        Totals totals,
        @Schema(description = "Theo ngày, đủ mọi ngày trong kỳ")
        List<Row> daily,
        List<Row> byRoute,
        List<Row> byMethod,
        List<Row> byChannel,
        @Schema(description = "Theo người thu hoặc người hoàn tiền")
        List<Row> byStaff
) {
    public record Row(String label, Totals totals) {}

    public record Totals(
            BigDecimal collected,
            BigDecimal refunded,
            BigDecimal net,
            long payments,
            @Schema(description = "Số vé của các khoản đã thu, không trừ vé hoàn")
            long tickets
    ) {
        public static final Totals ZERO = new Totals(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);

        public Totals plus(Totals other) {
            return new Totals(collected.add(other.collected), refunded.add(other.refunded), net.add(other.net),
                    payments + other.payments, tickets + other.tickets);
        }
    }
}
