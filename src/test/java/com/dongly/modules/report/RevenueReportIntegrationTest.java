package com.dongly.modules.report;

import com.dongly.common.exception.AppException;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.dashboard.dto.DashboardRange;
import com.dongly.modules.dashboard.service.DashboardService;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.modules.report.dto.RevenueReportResponse;
import com.dongly.modules.report.service.RevenueReportService;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RevenueReportIntegrationTest extends ReportTestFixture {

    @Autowired private RevenueReportService reportService;
    @Autowired private DashboardService dashboardService;
    @Autowired private CounterAndRefundPaymentService refundService;
    @Autowired private PaymentRepository paymentRepository;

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
}
