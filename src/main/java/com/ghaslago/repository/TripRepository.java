package com.ghaslago.repository;

import com.ghaslago.domain.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

public interface TripRepository extends JpaRepository<Trip, Long> {
    List<Trip> findByDriverIdAndStatusInOrderByCreatedAt(Long driverId, Collection<TripStatus> statuses);

    boolean existsByDriverIdAndStatusIn(Long driverId, Collection<TripStatus> statuses);

    Optional<Trip> findFirstByOrderIdAndStatusIn(Long orderId, Collection<TripStatus> statuses);
}
