package com.dongly.modules.booking.repository;

import com.dongly.modules.booking.entity.BookingItem;
import com.dongly.modules.booking.entity.BookingItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {

    List<BookingItem> findByBookingId(UUID bookingId);

    /**
     * Tìm danh sách BookingItem đang tích cực chiếm chỗ trên chuyến xe:
     * - Trạng thái CONFIRMED (đã bán).
     * - Hoặc trạng thái HELD (nhưng đơn booking cha chưa hết hạn tại thời điểm now).
     */
    @Query("""
        SELECT bi FROM BookingItem bi
        JOIN bi.booking b
        WHERE bi.trip.id = :tripId
          AND (
            bi.status = com.dongly.modules.booking.entity.BookingItemStatus.CONFIRMED
            OR (bi.status = com.dongly.modules.booking.entity.BookingItemStatus.HELD AND b.holdExpiresAt > :now)
          )
    """)
    List<BookingItem> findActiveItemsByTrip(@Param("tripId") UUID tripId, @Param("now") OffsetDateTime now);

    /**
     * Kiểm tra xem các ghế chỉ định có ghế nào đang bị chiếm chỗ (CONFIRMED hoặc HELD còn hạn) trên chuyến xe này không.
     */
    @Query("""
        SELECT bi FROM BookingItem bi
        JOIN bi.booking b
        WHERE bi.trip.id = :tripId
          AND bi.seat.id IN :seatIds
          AND (
            bi.status = com.dongly.modules.booking.entity.BookingItemStatus.CONFIRMED
            OR (bi.status = com.dongly.modules.booking.entity.BookingItemStatus.HELD AND b.holdExpiresAt > :now)
          )
    """)
    List<BookingItem> findConflictingSeats(
            @Param("tripId") UUID tripId,
            @Param("seatIds") Collection<UUID> seatIds,
            @Param("now") OffsetDateTime now
    );

    @Modifying
    @Query("""
        UPDATE BookingItem bi
        SET bi.status = com.dongly.modules.booking.entity.BookingItemStatus.EXPIRED,
            bi.updatedAt = :now
        WHERE bi.status = com.dongly.modules.booking.entity.BookingItemStatus.HELD
          AND bi.booking.id IN (
            SELECT b.id FROM Booking b
            WHERE b.status = com.dongly.modules.booking.entity.BookingStatus.EXPIRED
          )
    """)
    int expireOutdatedBookingItems(@Param("now") OffsetDateTime now);

    @Modifying
    @Query("""
        UPDATE BookingItem bi
        SET bi.status = com.dongly.modules.booking.entity.BookingItemStatus.EXPIRED,
            bi.updatedAt = :now
        WHERE bi.trip.id = :tripId
          AND bi.status = com.dongly.modules.booking.entity.BookingItemStatus.HELD
          AND bi.booking.id IN (
            SELECT b.id FROM Booking b
            WHERE b.status = com.dongly.modules.booking.entity.BookingStatus.EXPIRED
          )
    """)
    int expireOutdatedBookingItemsByTrip(@Param("tripId") UUID tripId, @Param("now") OffsetDateTime now);

    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE BookingItem bi
        SET bi.status = com.dongly.modules.booking.entity.BookingItemStatus.CANCELLED,
            bi.updatedAt = :now
        WHERE bi.booking.id = :bookingId
          AND bi.status = com.dongly.modules.booking.entity.BookingItemStatus.HELD
    """)
    int cancelHeldItems(@Param("bookingId") UUID bookingId, @Param("now") OffsetDateTime now);

    /** Danh sách hành khách đã xác nhận trên chuyến, kèm điểm đón/trả. */
    @Query("""
        SELECT bi FROM BookingItem bi
        JOIN FETCH bi.booking b
        JOIN FETCH b.customer c
        LEFT JOIN FETCH bi.pickupStop ps
        LEFT JOIN FETCH ps.stopPoint psp
        LEFT JOIN FETCH bi.dropoffStop ds
        LEFT JOIN FETCH ds.stopPoint dsp
        WHERE bi.trip.id = :tripId
          AND bi.status = com.dongly.modules.booking.entity.BookingItemStatus.CONFIRMED
    """)
    List<BookingItem> findConfirmedItemsForManifest(@Param("tripId") UUID tripId);

    /** Số ghế đã bán theo từng chuyến: [tripId, số ghế]. */
    @Query("""
        SELECT bi.trip.id, COUNT(bi) FROM BookingItem bi
        WHERE bi.trip.id IN :tripIds
          AND bi.status = com.dongly.modules.booking.entity.BookingItemStatus.CONFIRMED
        GROUP BY bi.trip.id
    """)
    List<Object[]> countConfirmedSeatsByTripIds(@Param("tripIds") Collection<UUID> tripIds);

    /** Mã ghế theo đơn: [bookingId, seatCode]. */
    @Query("SELECT i.booking.id, i.seatCode FROM BookingItem i WHERE i.booking.id IN :bookingIds ORDER BY i.seatCode")
    List<Object[]> findSeatCodes(@Param("bookingIds") java.util.Collection<UUID> bookingIds);
}
