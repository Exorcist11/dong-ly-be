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

    /** Các khoản đã thu trong khoảng thời gian: [paidAt, amount]. Giao dịch đã hoàn tiền không được tính. */
    @Query("""
        SELECT p.paidAt, p.amount FROM Payment p
        WHERE p.status = com.dongly.modules.booking.entity.PaymentStatus.PAID
          AND p.paidAt >= :from AND p.paidAt < :to
    """)
    List<Object[]> findPaidAmounts(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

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
