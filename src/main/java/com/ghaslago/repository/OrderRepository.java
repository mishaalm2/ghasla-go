package com.ghaslago.repository;

import com.ghaslago.domain.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

/** All queries are parameterized by JPA; user input is never concatenated into SQL. */
public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByReference(String reference);

    /** Locks the order row so that concurrent handoffs on one order run one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.reference = :reference")
    Optional<Order> findByReferenceForUpdate(@Param("reference") String reference);

    Optional<Order> findByCustomerIdAndRequestId(Long customerId, String requestId);

    List<Order> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<Order> findByProviderIdAndStatusInOrderByCreatedAtDesc(Long providerId, Collection<OrderStatus> statuses);

    List<Order> findByStatusInOrderByCreatedAtDesc(Collection<OrderStatus> statuses);

    boolean existsByReference(String reference);

    boolean existsByCustomerIdAndStatusIn(Long customerId, Collection<OrderStatus> statuses);

    List<Order> findByClosedAtBeforeAndAddressPurgedFalse(Instant before);
}
