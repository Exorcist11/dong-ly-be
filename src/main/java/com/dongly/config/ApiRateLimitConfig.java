package com.dongly.config;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.common.ratelimit.FixedWindowRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Clock;
import java.time.Duration;

/**
 * Giới hạn theo IP: tần suất gọi /api/v1/public/** và số lần đăng nhập sai (chống dò mật khẩu).
 */
@Configuration
public class ApiRateLimitConfig implements WebMvcConfigurer {

    private static final Duration ACTION_WINDOW = Duration.ofMinutes(10);
    private static final Duration READ_WINDOW = Duration.ofMinutes(1);

    private final PublicApiProperties properties;
    private final FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(Clock.systemUTC());

    public ApiRateLimitConfig(PublicApiProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                enforce(request);
                return true;
            }
        }).addPathPatterns("/api/v1/public/**");

        // Chỉ đếm lần sai để nhân viên dùng chung mạng văn phòng không bị chặn khi đăng nhập đúng
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (limiter.isExhausted("login:" + clientIp(request), properties.loginFailuresPerWindow())) {
                    throw new AppException(ErrorCode.RATE_LIMITED);
                }
                return true;
            }

            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
                if (response.getStatus() == HttpServletResponse.SC_UNAUTHORIZED) {
                    limiter.tryAcquire("login:" + clientIp(request), properties.loginFailuresPerWindow(), ACTION_WINDOW);
                }
            }
        }).addPathPatterns("/api/v1/auth/login");
    }

    private void enforce(HttpServletRequest request) {
        String path = request.getRequestURI();
        String ip = clientIp(request);
        boolean allowed;
        if (path.endsWith("/bookings/hold")) {
            allowed = limiter.tryAcquire("hold:" + ip, properties.holdsPerWindow(), ACTION_WINDOW);
        } else if (path.contains("/public/bookings/") || path.contains("/public/tickets/")) {
            allowed = limiter.tryAcquire("lookup:" + ip, properties.lookupsPerWindow(), ACTION_WINDOW);
        } else if (path.contains("/public/article")) {
            // Đếm riêng: một bài có nhiều ảnh, và lượt đọc tin không được làm hết lượt tìm chuyến
            allowed = limiter.tryAcquire("article:" + ip, properties.readsPerMinute() * 5, READ_WINDOW);
        } else {
            allowed = limiter.tryAcquire("read:" + ip, properties.readsPerMinute(), READ_WINDOW);
        }
        if (!allowed) {
            throw new AppException(ErrorCode.RATE_LIMITED);
        }
    }

    private String clientIp(HttpServletRequest request) {
        String header = properties.clientIpHeader();
        if (!header.isBlank()) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return request.getRemoteAddr();
    }
}
