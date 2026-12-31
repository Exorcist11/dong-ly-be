package com.dongly.modules.booking.repository;

import com.dongly.modules.booking.entity.Payment;
import com.dongly.modules.booking.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByTransactionCode(String transactionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.transactionCode = :transactionCode")
    Optional<Payment> findByTransactionCodeForUpdate(@Param("transactionCode") String transactionCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    /** Các khoản đã thu trong khoảng thời gian: [paidAt, amount], kể cả khoản sau đó được hoàn. */
    @Query("""
        SELECT p.paidAt, p.amount FROM Payment p
        WHERE p.status IN (com.dongly.modules.booking.entity.PaymentStatus.PAID,
                           com.dongly.modules.booking.entity.PaymentStatus.REFUNDED)
          AND p.paidAt >= :from AND p.paidAt < :to
    """)
    List<Object[]> findPaidAmounts(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Như {@link #findPaidAmounts} nhưng kèm đơn, khách và tuyến để lập báo cáo. */
    @Query("""
        SELECT p FROM Payment p
        JOIN FETCH p.booking b
        JOIN FETCH b.customer
        JOIN FETCH b.trip t
        JOIN FETCH t.route
        WHERE p.status IN (com.dongly.modules.booking.entity.PaymentStatus.PAID,
                           com.dongly.modules.booking.entity.PaymentStatus.REFUNDED)
          AND p.paidAt >= :from AND p.paidAt < :to
    """)
    List<Payment> findCollected(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Số ghế của từng khoản đã thu: [paymentId, count]. */
    @Query("""
        SELECT p.id, COUNT(i) FROM Payment p
        JOIN p.booking b
        JOIN b.items i
        WHERE p.status IN (com.dongly.modules.booking.entity.PaymentStatus.PAID,
                           com.dongly.modules.booking.entity.PaymentStatus.REFUNDED)
          AND p.paidAt >= :from AND p.paidAt < :to
        GROUP BY p.id
    """)
    List<Object[]> countSeatsOfCollected(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Tiền đã thu của từng chuyến, kể cả khoản sau đó được hoàn: [tripId, amount]. */
    @Query("""
        SELECT b.trip.id, SUM(p.amount) FROM Payment p
        JOIN p.booking b
        WHERE p.status IN (com.dongly.modules.booking.entity.PaymentStatus.PAID,
                           com.dongly.modules.booking.entity.PaymentStatus.REFUNDED)
          AND b.trip.id IN :tripIds
        GROUP BY b.trip.id
    """)
    List<Object[]> sumCollectedByTrip(@Param("tripIds") Collection<UUID> tripIds);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);

    Optional<Payment> findFirstByBookingIdAndStatus(UUID bookingId, PaymentStatus status);

    Optional<Payment> findFirstByBookingIdOrderByCreatedAtDesc(UUID bookingId);

    @Query("""
        SELECT p FROM Payment p
        WHERE p.status = com.dongly.modules.booking.entity.PaymentStatus.PENDING
          AND p.expiredAt < :now
    """)
    List<Payment> findExpiredPendingPayments(@Param("now") OffsetDateTime now);
}
