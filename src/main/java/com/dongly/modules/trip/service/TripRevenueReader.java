package com.dongly.modules.trip.service;

import com.dongly.modules.booking.repository.PaymentRepository;
import com.dongly.modules.payment.repository.PaymentAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tiền vé thực thu của từng chuyến: mọi khoản đã thu trừ mọi khoản đã hoàn, bất kể thu hay hoàn ngày nào. */
@Component
@RequiredArgsConstructor
public class TripRevenueReader {

    private final PaymentRepository paymentRepository;
    private final PaymentAuditLogRepository auditLogRepository;

    public Map<UUID, BigDecimal> netByTrip(Collection<UUID> tripIds) {
        if (tripIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, BigDecimal> result = new HashMap<>();
        add(result, paymentRepository.sumCollectedByTrip(tripIds), false);
        add(result, auditLogRepository.sumRefundedByTrip(tripIds), true);
        return result;
    }

    private static void add(Map<UUID, BigDecimal> result, List<Object[]> rows, boolean subtract) {
        for (Object[] row : rows) {
            BigDecimal amount = (BigDecimal) row[1];
            result.merge((UUID) row[0], subtract ? amount.negate() : amount, BigDecimal::add);
        }
    }
}
