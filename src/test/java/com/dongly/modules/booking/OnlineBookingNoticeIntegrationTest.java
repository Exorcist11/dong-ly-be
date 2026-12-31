package com.dongly.modules.booking;

import com.dongly.modules.booking.service.OnlineBookingNoticeService;
import com.dongly.modules.booking.service.OnlineBookingNoticeService.OnlineBookingHeld;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OnlineBookingNoticeIntegrationTest {

    private static final String URL = "/api/v1/crm/online-bookings";

    @Autowired private MockMvc mockMvc;
    @Autowired private OnlineBookingNoticeService noticeService;
    @Autowired private ApplicationEventPublisher publisher;
    @Autowired private TransactionTemplate transaction;

    @Test
    @WithMockUser(authorities = "BOOKING_READ")
    @DisplayName("Chỉ báo khi giao dịch giữ ghế đã lưu, và tín hiệu không kèm dữ liệu đơn")
    void stream_signalsOnlyAfterCommit() throws Exception {
        MvcResult stream = mockMvc.perform(get(URL + "/stream"))
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andReturn();

        transaction.executeWithoutResult(tx -> {
            publisher.publishEvent(new OnlineBookingHeld("DL-HUY"));
            tx.setRollbackOnly();
        });
        waitFor(stream, "event:ready");
        assertThat(stream.getResponse().getContentAsString()).doesNotContain("event:booking");

        transaction.executeWithoutResult(tx -> publisher.publishEvent(new OnlineBookingHeld("DL-MOI")));
        waitFor(stream, "event:booking");
        assertThat(stream.getResponse().getContentAsString()).doesNotContain("DL-MOI");
    }

    @Test
    @WithMockUser(authorities = "BOOKING_READ")
    @DisplayName("Đọc được danh sách đơn đặt trên web")
    void recent_isReadable() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        assertThat(noticeService.findRecent()).hasSizeLessThanOrEqualTo(20);
    }

    @Test
    @WithMockUser(authorities = "ROUTE_READ")
    @DisplayName("Thiếu quyền BOOKING_READ thì không nghe được và không đọc được")
    void withoutPermission_isForbidden() throws Exception {
        mockMvc.perform(get(URL + "/stream")).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isForbidden());
    }

    private static void waitFor(MvcResult stream, String text) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (!stream.getResponse().getContentAsString().contains(text)) {
            assertThat(Instant.now()).as("Chờ " + text).isBefore(deadline);
            Thread.sleep(20);
        }
    }
}
