package com.dongly.modules.booking.repository;

import com.dongly.modules.booking.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Optional<Ticket> findByTicketCode(String ticketCode);

    Optional<Ticket> findByBookingItemId(UUID bookingItemId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT t FROM Ticket t WHERE t.ticketCode = :ticketCode")
    Optional<Ticket> findByTicketCodeForUpdate(@org.springframework.data.repository.query.Param("ticketCode") String ticketCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT t FROM Ticket t WHERE t.bookingItem.id IN :bookingItemIds")
    java.util.List<Ticket> findByBookingItemIdInForUpdate(@org.springframework.data.repository.query.Param("bookingItemIds") java.util.Collection<UUID> bookingItemIds);

    boolean existsByTicketCode(String ticketCode);

    /** Thời điểm phát hành của các vé còn hiệu lực trong khoảng thời gian. */
    @org.springframework.data.jpa.repository.Query("""
        SELECT t.issuedAt FROM Ticket t
        WHERE t.status <> com.dongly.modules.booking.entity.TicketStatus.CANCELLED
          AND t.issuedAt >= :from AND t.issuedAt < :to
    """)
    java.util.List<java.time.OffsetDateTime> findIssuedTimes(
            @org.springframework.data.repository.query.Param("from") java.time.OffsetDateTime from,
            @org.springframework.data.repository.query.Param("to") java.time.OffsetDateTime to);

    @org.springframework.data.jpa.repository.Query("""
        SELECT t FROM Ticket t
        JOIN FETCH t.bookingItem bi
        JOIN FETCH bi.booking b
        LEFT JOIN FETCH bi.trip tr
        LEFT JOIN FETCH tr.route r
        LEFT JOIN FETCH tr.vehicle v
        WHERE bi.booking.id = :bookingId
        ORDER BY bi.seatCode ASC
    """)
    java.util.List<Ticket> findByBookingId(@org.springframework.data.repository.query.Param("bookingId") UUID bookingId);

    @org.springframework.data.jpa.repository.Query("""
        SELECT t FROM Ticket t
        JOIN FETCH t.bookingItem bi
        JOIN FETCH bi.booking b
        LEFT JOIN FETCH b.customer c
        LEFT JOIN FETCH bi.trip tr
        LEFT JOIN FETCH tr.route r
        LEFT JOIN FETCH tr.vehicle v
        LEFT JOIN FETCH bi.pickupStop ps
        LEFT JOIN FETCH ps.stopPoint psp
        LEFT JOIN FETCH bi.dropoffStop ds
        LEFT JOIN FETCH ds.stopPoint dsp
        WHERE t.ticketCode = :ticketCode
    """)
    Optional<Ticket> findByTicketCodeWithDetails(@org.springframework.data.repository.query.Param("ticketCode") String ticketCode);

    @org.springframework.data.jpa.repository.Query("""
        SELECT t FROM Ticket t
        JOIN FETCH t.bookingItem bi
        JOIN FETCH bi.booking b
        WHERE bi.id IN :bookingItemIds
    """)
    java.util.List<Ticket> findByBookingItemIdIn(@org.springframework.data.repository.query.Param("bookingItemIds") java.util.Collection<UUID> bookingItemIds);
}
