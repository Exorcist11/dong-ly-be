package com.dongly.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.UUID;

/**
 * Dịch vụ sinh và xác thực mã JWT có chữ ký số (HMAC-SHA256) cho vé điện tử (QR Ticket).
 * Không lưu trữ PII (thông tin định danh cá nhân nhạy cảm) bên trong QR payload.
 */
@Slf4j
@Service
public class QrTokenService {

    private static final String ISSUER = "dongly-transport";
    private static final String AUDIENCE = "ticket-scanner";
    private static final String CLAIM_TICKET_ID = "tid";
    private static final String CLAIM_BOOKING_CODE = "bid";
    private static final String CLAIM_TRIP_CODE = "trid";
    private static final String CLAIM_SEAT_CODE = "seat";

    private final SecretKey secretKey;

    public QrTokenService(JwtProperties jwtProperties) {
        String secret = jwtProperties.secret();
        if (secret == null || secret.trim().length() < 32) {
            String fallback = "dong-ly-backend-fallback-secret-key-for-development-must-be-at-least-256-bits";
            this.secretKey = Keys.hmacShaKeyFor(fallback.getBytes(StandardCharsets.UTF_8));
        } else {
            this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Tạo JWT QR Token cho vé điện tử.
     * Hạn sử dụng của token được gắn với chuyến đi (giờ xuất bến + 24 giờ đệm), hoặc tối thiểu 7 ngày.
     */
    public String generateTicketQrToken(
            UUID ticketId,
            String ticketCode,
            String bookingCode,
            String tripCode,
            String seatCode,
            OffsetDateTime departureTime,
            OffsetDateTime issuedAt
    ) {
        Instant now = issuedAt != null ? issuedAt.toInstant() : Instant.now();
        Instant expiry;
        if (departureTime != null) {
            expiry = departureTime.plusDays(1).toInstant();
            // Đảm bảo hạn QR không sớm hơn thời điểm tạo
            if (expiry.isBefore(now)) {
                expiry = now.plusSeconds(86400 * 7);
            }
        } else {
            expiry = now.plusSeconds(86400 * 7); // Mặc định 7 ngày
        }

        return Jwts.builder()
                .issuer(ISSUER)
                .audience().add(AUDIENCE).and()
                .subject(ticketCode)
                .claim(CLAIM_TICKET_ID, ticketId != null ? ticketId.toString() : null)
                .claim(CLAIM_BOOKING_CODE, bookingCode)
                .claim(CLAIM_TRIP_CODE, tripCode)
                .claim(CLAIM_SEAT_CODE, seatCode)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(secretKey)
                .compact();
    }

    /**
     * Xác minh chữ ký số và giải mã Claims từ QR JWT Token.
     */
    public Claims parseAndVerifyQrToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(secretKey)
                    .requireIssuer(ISSUER)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Mã QR vé điện tử không hợp lệ hoặc đã hết hạn: {}", e.getMessage());
            throw new IllegalArgumentException("Mã QR vé điện tử không hợp lệ hoặc đã bị chỉnh sửa trái phép", e);
        }
    }

    /**
     * Mã vé trong QR đã xác minh chữ ký. Không dùng claim "tid" để tìm vé: các vé phát hành lần đầu
     * mang ID khác với ID được lưu trong DB.
     */
    public String verifiedTicketCode(String token) {
        Claims claims = parseAndVerifyQrToken(token);
        if (claims.getAudience() == null || !claims.getAudience().contains(AUDIENCE) || claims.getSubject() == null) {
            throw new IllegalArgumentException("Token không phải mã QR của vé");
        }
        return claims.getSubject();
    }

    /**
     * Kiểm tra nhanh tính toàn vẹn của token QR mà không ném ngoại lệ.
     */
    public boolean isValidQrToken(String token) {
        try {
            parseAndVerifyQrToken(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
