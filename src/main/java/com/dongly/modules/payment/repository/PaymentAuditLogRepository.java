package com.dongly.modules.payment.repository;

import com.dongly.modules.payment.entity.PaymentAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface PaymentAuditLogRepository extends JpaRepository<PaymentAuditLog, UUID> {

    List<PaymentAuditLog> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);

    /** Các lần hoàn tiền trong khoảng thời gian, kèm đơn, khách và tuyến. */
    @Query("""
        SELECT a FROM PaymentAuditLog a
        JOIN FETCH a.payment p
        JOIN FETCH p.booking b
        JOIN FETCH b.customer
        JOIN FETCH b.trip t
        JOIN FETCH t.route
        WHERE a.toStatus = com.dongly.modules.booking.entity.PaymentStatus.REFUNDED
          AND a.createdAt >= :from AND a.createdAt < :to
    """)
    List<PaymentAuditLog> findRefunds(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Tiền đã hoàn của từng chuyến: [tripId, amount]. */
    @Query("""
        SELECT b.trip.id, SUM(a.amount) FROM PaymentAuditLog a
        JOIN a.booking b
        WHERE a.toStatus = com.dongly.modules.booking.entity.PaymentStatus.REFUNDED
          AND b.trip.id IN :tripIds
        GROUP BY b.trip.id
    """)
    List<Object[]> sumRefundedByTrip(@Param("tripIds") Collection<UUID> tripIds);

    List<PaymentAuditLog> findByPaymentIdOrderByCreatedAtDesc(UUID paymentId);
}
