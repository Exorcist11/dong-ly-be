package com.dongly.modules.dashboard;

import com.dongly.common.exception.AppException;
import com.dongly.modules.payment.adapter.mock.MockPaymentGatewayAdapter;
import com.dongly.modules.payment.adapter.vnpay.VNPayPaymentGatewayAdapter;
import com.dongly.modules.payment.config.PaymentGatewayProperties;
import com.dongly.modules.payment.port.PaymentGatewayRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardAndPaymentSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(authorities = "USER_READ")
    @DisplayName("Tài khoản không có quyền đặt vé không xem được dashboard và không tạo được thanh toán")
    void withoutBookingAuthority_isForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/payments/" + UUID.randomUUID() + "/status")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/payments/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\",\"gatewayProvider\":\"MOCK\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "BOOKING_READ")
    @DisplayName("Có BOOKING_READ nhưng thiếu PAYMENT_READ thì không nhận doanh thu")
    void withoutPaymentRead_revenueIsHidden() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary").param("range", "LAST_7_DAYS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.daily.length()").value(7))
                .andExpect(jsonPath("$.data.revenue").doesNotExist());
    }

    @Test
    @DisplayName("Cổng MOCK bị tắt và VNPAY thiếu khóa bí mật đều bị từ chối")
    void disabledGateways_areRejected() {
        PaymentGatewayProperties properties = new PaymentGatewayProperties();
        properties.getGateways().getMock().setEnabled(false);
        properties.getGateways().getVnpay().setHashSecret("");
        PaymentGatewayRegistry registry = new PaymentGatewayRegistry(List.of(
                new MockPaymentGatewayAdapter(properties), new VNPayPaymentGatewayAdapter(properties)));

        assertThatThrownBy(() -> registry.getGateway("MOCK")).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> registry.getGateway("VNPAY")).isInstanceOf(AppException.class);
    }
}
