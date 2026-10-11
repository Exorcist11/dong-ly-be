package com.dongly.modules.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.payment")
public class PaymentGatewayProperties {

    private Gateways gateways = new Gateways();

    @Getter
    @Setter
    public static class Gateways {
        private VNPayProps vnpay = new VNPayProps();
        private MockProps mock = new MockProps();
    }

    @Getter
    @Setter
    public static class VNPayProps {
        private boolean enabled = true;
        private String tmnCode = "DEMOTMN1";
        private String hashSecret = "DEMOHASHSECRET123456789012345678901234567890";
        private String paymentUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        private String returnUrl = "http://localhost:4200/payment/vnpay-return";
        private String queryUrl = "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction";
        private int timeoutSeconds = 15;
    }

    @Getter
    @Setter
    public static class MockProps {
        private boolean enabled = true;
        private String secretKey = "dongly-mock-payment-secret-key-123456";
        private String checkoutBaseUrl = "http://localhost:8080/api/v1/payments/mock-portal";
    }
}
