package com.dongly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Giới hạn chống lạm dụng cho các API công khai của trang đặt vé (khách không đăng nhập).
 *
 * @param clientIpHeader         Header chứa IP thật do proxy tin cậy ghi đè (ví dụ CF-Connecting-IP); để trống thì dùng IP kết nối
 * @param holdMinutes            Thời gian giữ ghế của đơn đặt trực tuyến (đơn CRM cố định 10 phút)
 * @param maxSeatsPerBooking     Số ghế tối đa trong một đơn
 * @param maxActiveHoldsPerPhone Số đơn đang giữ chỗ tối đa của một số điện thoại
 * @param holdsPerWindow         Số lượt giữ ghế tối đa của một IP trong mỗi 10 phút
 * @param lookupsPerWindow       Số lượt tra cứu/hủy tối đa của một IP trong mỗi 10 phút
 * @param readsPerMinute         Số lượt xem tuyến, chuyến, sơ đồ ghế tối đa của một IP mỗi phút
 * @param loginFailuresPerWindow Số lần đăng nhập sai tối đa của một IP trong mỗi 10 phút
 */
@ConfigurationProperties(prefix = "app.public-api")
public record PublicApiProperties(
        @DefaultValue("") String clientIpHeader,
        @DefaultValue("30") int holdMinutes,
        @DefaultValue("5") int maxSeatsPerBooking,
        @DefaultValue("2") int maxActiveHoldsPerPhone,
        @DefaultValue("10") int holdsPerWindow,
        @DefaultValue("30") int lookupsPerWindow,
        @DefaultValue("120") int readsPerMinute,
        @DefaultValue("20") int loginFailuresPerWindow
) {
}
