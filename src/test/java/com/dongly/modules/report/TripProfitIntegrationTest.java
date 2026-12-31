package com.dongly.modules.report;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.booking.dto.BookingResponse;
import com.dongly.modules.payment.dto.ManualRefundRequest;
import com.dongly.modules.payment.service.CounterAndRefundPaymentService;
import com.dongly.modules.report.dto.TripProfitReportResponse;
import com.dongly.modules.report.service.TripProfitReportService;
import com.dongly.modules.trip.dto.ExpenseLine;
import com.dongly.modules.trip.dto.SaveTripExpensesRequest;
import com.dongly.modules.trip.dto.TripExpenseSheetResponse;
import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripStatus;
import com.dongly.modules.trip.service.TripExpenseService;
import com.dongly.security.CurrentUser;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import static com.dongly.modules.trip.entity.ExpenseCategory.DRIVER_WAGE;
import static com.dongly.modules.trip.entity.ExpenseCategory.FUEL;
import static com.dongly.modules.trip.entity.ExpenseCategory.TOLL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TripProfitIntegrationTest extends ReportTestFixture {

    @Autowired private TripExpenseService expenseService;
    @Autowired private TripProfitReportService profitService;
    @Autowired private CounterAndRefundPaymentService refundService;

    private final CurrentUser operator = new CurrentUser(UUID.randomUUID(), "dieu_hanh", "b@dongly.vn", Set.of("OPERATOR"),
            Set.of("TRIP_EXPENSE_READ", "TRIP_EXPENSE_MANAGE"));
    private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), "chu_xe", "c@dongly.vn", Set.of("ADMIN"),
            Set.of("TRIP_EXPENSE_READ", "TRIP_EXPENSE_MANAGE", "PAYMENT_READ"));

    @Test
    @DisplayName("Lãi = tiền vé thực thu (đã trừ hoàn) trừ chi phí")
    void profit_isNetRevenueMinusExpenses() {
        BookingResponse refunded = confirm(hold(a1), a1, firstStop, "200000.00");
        confirm(hold(a2), a2, firstStop, "200000.00");
        transactionService.cancelBooking(refunded.getId(), "Khách hủy", staff);
        refundService.recordManualRefund(ManualRefundRequest.builder().bookingId(refunded.getId())
                .refundAmount(new BigDecimal("150000")).reason("Hoàn 75%").build(), staff);
        em.flush();
        saveExpenses(line(FUEL, "100000"), line(TOLL, "35000"), line(DRIVER_WAGE, "200000"));

        TripProfitReportResponse.TripRow row = tripRow(true);

        assertThat(row.revenue()).isEqualByComparingTo("250000");
        assertThat(row.expenses()).isEqualByComparingTo("335000");
        assertThat(row.profit()).isEqualByComparingTo("-85000");
        assertThat(row.tickets()).isEqualTo(1);
        assertThat(expenseService.getSheet(trip.getId(), admin).revenue()).isEqualByComparingTo("250000");
    }

    @Test
    @DisplayName("Không có quyền PAYMENT_READ thì không thấy doanh thu và lãi ở mọi chỗ")
    void withoutPaymentRead_revenueIsHidden() throws Exception {
        confirm(hold(a1), a1, firstStop, "200000.00");
        saveExpenses(line(FUEL, "100000"));

        assertThat(expenseService.getSheet(trip.getId(), operator).revenue()).isNull();
        TripProfitReportResponse report = report(false);
        assertThat(report.totals().revenue()).isNull();
        assertThat(report.totals().profit()).isNull();
        assertThat(report.byRoute()).allMatch(g -> g.totals().revenue() == null && g.totals().profit() == null);
        assertThat(report.trips()).allMatch(t -> t.revenue() == null && t.profit() == null);

        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(
                profitService.exportWorkbook(today, today.plusDays(1), false)))) {
            for (var sheet : workbook.getSheets().toList()) {
                assertThat(sheet.read()).noneMatch(r -> r.stream()
                        .anyMatch(c -> c != null && ("Doanh thu".equals(c.getText()) || "Lãi".equals(c.getText()))));
            }
        }
    }

    @Test
    @DisplayName("Người khác vừa sửa thì không ghi đè; lưu lại đúng phiên bản thì được")
    void staleRevision_isRejected() {
        String opened = expenseService.getSheet(trip.getId(), operator).revision();
        TripExpenseSheetResponse first = saveExpenses(line(FUEL, "100000"));

        assertThatThrownBy(() -> expenseService.save(trip.getId(),
                new SaveTripExpensesRequest(List.of(line(FUEL, "999")), opened), admin))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_ALREADY_EXISTS));

        TripExpenseSheetResponse second = expenseService.save(trip.getId(),
                new SaveTripExpensesRequest(List.of(line(FUEL, "120000"), line(TOLL, "0")), first.revision()), admin);
        em.clear();
        assertThat(expenseService.getSheet(trip.getId(), operator).revision()).isEqualTo(second.revision());
        assertThat(second.expenses()).extracting(ExpenseLine::category).containsExactly(FUEL, TOLL);
        assertThat(second.totalExpenses()).isEqualByComparingTo("120000");
        assertThat(second.updatedBy()).isEqualTo("chu_xe");
    }

    @Test
    @DisplayName("Bỏ trống một loại thì loại đó bị xóa, bỏ trống hết thì chuyến trở lại chưa nhập")
    void omittedCategory_isRemoved() {
        saveExpenses(line(FUEL, "100000"), line(TOLL, "35000"));
        assertThat(saveExpenses(line(TOLL, "35000")).expenses()).extracting(ExpenseLine::category).containsExactly(TOLL);
        saveExpenses();
        em.clear();

        assertThat(tripRow(true).expenses()).isNull();
        assertThat(tripRow(true).profit()).isNull();
    }

    @Test
    @DisplayName("Chỉ chuyến đã chạy mới bị nhắc nhập chi phí; gợi ý lấy từ chuyến cùng tuyến trước đó")
    void missingExpenses_andPrevious() {
        assertThat(tripRow(true).missingExpenses()).isFalse();
        saveExpenses(line(FUEL, "100000"));
        assertThat(expenseService.getSheet(trip.getId(), operator).previous()).isNull();

        Trip later = save(Trip.builder().code(trip.getCode() + "B").route(trip.getRoute()).vehicle(trip.getVehicle())
                .driver(trip.getDriver()).assistantDriver(trip.getAssistantDriver())
                .departureTime(trip.getDepartureTime().plusHours(8))
                .estimatedArrivalTime(trip.getEstimatedArrivalTime().plusHours(8))
                .basePrice(trip.getBasePrice()).status(TripStatus.SCHEDULED).build());
        em.flush();
        TripExpenseSheetResponse.Previous previous = expenseService.getSheet(later.getId(), operator).previous();
        assertThat(previous.tripCode()).isEqualTo(trip.getCode());
        assertThat(previous.expenses()).hasSize(1);

        saveExpenses();
        trip.setDepartureTime(OffsetDateTime.now().minusMinutes(1));
        em.flush();
        assertThat(profitService.getReport(today.minusDays(1), today, true).trips())
                .filteredOn(t -> t.tripId().equals(trip.getId())).allMatch(TripProfitReportResponse.TripRow::missingExpenses);
    }

    @Test
    @DisplayName("Các bảng con cộng lại bằng tổng")
    void groups_addUpToTotals() {
        confirm(hold(a1), a1, firstStop, "200000.00");
        saveExpenses(line(FUEL, "100000"), line(TOLL, "35000"));
        TripProfitReportResponse report = report(true);

        for (List<TripProfitReportResponse.Group> groups : List.of(report.byRoute(), report.byVehicle())) {
            assertThat(groups.stream().map(g -> g.totals().profit()).reduce(BigDecimal.ZERO, BigDecimal::add))
                    .isEqualByComparingTo(report.totals().profit());
        }
        assertThat(report.byCategory().stream().map(TripProfitReportResponse.CategoryTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(report.totals().expenses());
    }

    @Test
    @WithMockUser(authorities = {"TRIP_READ", "TRIP_EXPENSE_READ"})
    @DisplayName("Chỉ có quyền xem thì không lưu được")
    void readOnly_cannotSave() throws Exception {
        mockMvc.perform(get(url())).andExpect(status().isOk());
        mockMvc.perform(put(url()).contentType(MediaType.APPLICATION_JSON).content(body("1000")))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"TRIP_READ", "TRIP_MANAGE", "PAYMENT_READ"})
    @DisplayName("Thiếu quyền chi phí thì không xem được lương và lãi lỗ")
    void withoutExpenseRead_isForbidden() throws Exception {
        mockMvc.perform(get(url())).andExpect(status().isForbidden());
        for (String path : List.of("", "/export")) {
            mockMvc.perform(get("/api/v1/reports/trip-profit" + path + "?from=" + today + "&to=" + today))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(authorities = "TRIP_EXPENSE_MANAGE")
    @DisplayName("Từ chối số tiền âm, số lẻ, quá lớn và loại chi phí lạ")
    void invalidAmount_isBadRequest() throws Exception {
        for (String amount : List.of("-1", "1000.5", "1000000000", "null")) {
            mockMvc.perform(put(url()).contentType(MediaType.APPLICATION_JSON).content(body(amount)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(put(url()).contentType(MediaType.APPLICATION_JSON)
                .content(body("1").replace("FUEL", "BRIBE"))).andExpect(status().isBadRequest());
    }

    private String url() {
        return "/api/v1/trips/" + trip.getId() + "/expenses";
    }

    private static String body(String amount) {
        return "{\"revision\":\"x\",\"expenses\":[{\"category\":\"FUEL\",\"amount\":" + amount + "}]}";
    }

    private static ExpenseLine line(ExpenseCategory category, String amount) {
        return new ExpenseLine(category, new BigDecimal(amount), null);
    }

    private TripExpenseSheetResponse saveExpenses(ExpenseLine... lines) {
        String revision = expenseService.getSheet(trip.getId(), operator).revision();
        return expenseService.save(trip.getId(), new SaveTripExpensesRequest(List.of(lines), revision), operator);
    }

    /** Chuyến mẫu chạy sau một giờ nữa nên có thể rơi sang ngày mai. */
    private TripProfitReportResponse report(boolean includeRevenue) {
        return profitService.getReport(today, today.plusDays(1), includeRevenue);
    }

    private TripProfitReportResponse.TripRow tripRow(boolean includeRevenue) {
        return report(includeRevenue).trips().stream()
                .filter(row -> row.tripId().equals(trip.getId())).findFirst().orElseThrow();
    }
}
