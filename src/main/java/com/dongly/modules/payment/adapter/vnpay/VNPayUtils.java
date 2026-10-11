package com.dongly.modules.payment.adapter.vnpay;

import lombok.extern.slf4j.Slf4j;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Tiện ích hỗ trợ mã hóa HMAC-SHA512, xây dựng chuỗi truy vấn và kiểm tra checksum theo chuẩn VNPay 2.1.0.
 */
@Slf4j
public final class VNPayUtils {

    private VNPayUtils() {
    }

    /**
     * Tính mã băm HMAC-SHA512.
     */
    public static String hmacSHA512(final String key, final String data) {
        try {
            if (key == null || data == null) {
                throw new NullPointerException();
            }
            final Mac hmac512 = Mac.getInstance("HmacSHA512");
            byte[] hmacKeyBytes = key.getBytes(StandardCharsets.UTF_8);
            final SecretKeySpec secretKey = new SecretKeySpec(hmacKeyBytes, "HmacSHA512");
            hmac512.init(secretKey);
            byte[] dataBytes = data.getBytes(StandardCharsets.UTF_8);
            byte[] result = hmac512.doFinal(dataBytes);
            StringBuilder sb = new StringBuilder(2 * result.length);
            for (byte b : result) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception ex) {
            log.error("Lỗi khi tính toán HMAC-SHA512 cho VNPay: {}", ex.getMessage());
            return "";
        }
    }

    /**
     * Tạo chuỗi dữ liệu băm và chuỗi query URL từ danh sách tham số (được sắp xếp theo thứ tự a-z).
     */
    public static String buildHashDataAndQuery(Map<String, String> fields, StringBuilder query) {
        List<String> fieldNames = new ArrayList<>(fields.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();

        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = fields.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                // Build hash data
                hashData.append(fieldName);
                hashData.append('=');
                hashData.append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));

                // Build query
                query.append(URLEncoder.encode(fieldName, StandardCharsets.US_ASCII));
                query.append('=');
                query.append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));

                if (itr.hasNext()) {
                    query.append('&');
                    hashData.append('&');
                }
            }
        }
        return hashData.toString();
    }

    /**
     * Xác minh chữ ký số (vnp_SecureHash) từ callback của VNPay.
     */
    public static boolean verifySecureHash(Map<String, String> params, String secretKey) {
        String vnpSecureHash = params.get("vnp_SecureHash");
        if (vnpSecureHash == null || vnpSecureHash.isBlank()) {
            return false;
        }

        List<String> fieldNames = new ArrayList<>(params.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();

        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = params.get(fieldName);
            if (!"vnp_SecureHash".equals(fieldName) && !"vnp_SecureHashType".equals(fieldName)) {
                if (fieldValue != null && !fieldValue.isEmpty()) {
                    hashData.append(fieldName);
                    hashData.append('=');
                    hashData.append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                    if (itr.hasNext()) {
                        hashData.append('&');
                    }
                }
            }
        }

        // Bỏ ký tự & cuối nếu có
        String rawHash = hashData.toString();
        if (rawHash.endsWith("&")) {
            rawHash = rawHash.substring(0, rawHash.length() - 1);
        }

        String calculatedHash = hmacSHA512(secretKey, rawHash);
        return calculatedHash.equalsIgnoreCase(vnpSecureHash);
    }
}
