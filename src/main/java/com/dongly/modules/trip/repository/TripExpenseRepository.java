package com.dongly.modules.trip.repository;

import com.dongly.modules.trip.entity.TripExpense;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface TripExpenseRepository extends JpaRepository<TripExpense, UUID> {

    List<TripExpense> findByTripId(UUID tripId);

    List<TripExpense> findByTripIdIn(Collection<UUID> tripIds);

    /** Các chuyến cùng tuyến chạy trước đó đã nhập chi phí, gần nhất trước. */
    @Query("""
        SELECT t.id FROM Trip t
        WHERE t.route.id = :routeId
          AND t.id <> :tripId
          AND t.departureTime < :before
          AND EXISTS (SELECT 1 FROM TripExpense e WHERE e.trip = t)
        ORDER BY t.departureTime DESC
    """)
    List<UUID> findPreviousTripIdsWithExpenses(@Param("tripId") UUID tripId, @Param("routeId") UUID routeId,
                                               @Param("before") OffsetDateTime before, Limit limit);
}
