package com.ghaslago.repository;

import com.ghaslago.domain.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

public interface PickupSlotRepository extends JpaRepository<PickupSlot, Long> {
    List<PickupSlot> findByProviderIdAndStartsAtAfterOrderByStartsAt(Long providerId, LocalDateTime after);

    boolean existsByProviderIdAndStartsAt(Long providerId, LocalDateTime startsAt);

    /** Atomic reservation: the row is updated only while a place is still free (FR-03). */
    @Modifying(flushAutomatically = true)
    @Query("update PickupSlot s set s.booked = s.booked + 1 where s.id = :id and s.booked < s.capacity")
    int reserve(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update PickupSlot s set s.booked = s.booked - 1 where s.id = :id and s.booked > 0")
    int release(@Param("id") Long id);
}
