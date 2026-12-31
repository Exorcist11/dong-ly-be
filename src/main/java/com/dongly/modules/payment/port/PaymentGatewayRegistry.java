package com.dongly.modules.payment.port;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry quản lý danh sách các cổng thanh toán được đăng ký trong hệ thống.
 * Hỗ trợ mở rộng động các cổng mới theo cơ chế Open-Closed Principle.
 */
@Slf4j
@Component
public class PaymentGatewayRegistry {

    private final Map<String, PaymentGatewayPort> gatewayMap = new ConcurrentHashMap<>();

    public PaymentGatewayRegistry(List<PaymentGatewayPort> gatewayPorts) {
        for (PaymentGatewayPort port : gatewayPorts) {
            String key = port.getProvider().toUpperCase();
            gatewayMap.put(key, port);
            log.info("Đã đăng ký cổng thanh toán: {}", key);
        }
    }

    public PaymentGatewayPort getGateway(String provider) {
        if (provider == null || provider.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Nhà cung cấp cổng thanh toán không được để trống");
        }
        PaymentGatewayPort port = gatewayMap.get(provider.trim().toUpperCase());
        if (port == null || !port.isEnabled()) {
            throw new AppException(
                    ErrorCode.INVALID_ARGUMENT,
                    "Cổng thanh toán '" + provider + "' chưa được hỗ trợ. Các cổng khả dụng: " + getSupportedProviders()
            );
        }
        return port;
    }

    public boolean isSupported(String provider) {
        return provider != null && getSupportedProviders().contains(provider.trim().toUpperCase());
    }

    public Set<String> getSupportedProviders() {
        return gatewayMap.values().stream()
                .filter(PaymentGatewayPort::isEnabled)
                .map(port -> port.getProvider().toUpperCase())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
}
