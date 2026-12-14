package com.ghaslago.repository;

import com.ghaslago.domain.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {
    Optional<OrderEvent> findByEventId(String eventId);

    List<OrderEvent> findByOrderIdOrderById(Long orderId);
}
