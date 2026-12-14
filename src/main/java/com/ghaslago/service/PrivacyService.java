package com.ghaslago.service;

import com.ghaslago.config.AppProperties;
import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Retention and deletion rules from Assignment 3, A5. */
@Service
public class PrivacyService {

    private static final Logger log = LoggerFactory.getLogger(PrivacyService.class);
    private static final Set<OrderStatus> OPEN =
            EnumSet.complementOf(EnumSet.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED));

    private final UserRepository users;
    private final OrderRepository orders;
    private final AuthSessionRepository sessions;
    private final PasswordEncoder encoder;
    private final AppProperties props;
    private final Clock clock;

    public PrivacyService(UserRepository users, OrderRepository orders, AuthSessionRepository sessions,
                          PasswordEncoder encoder, AppProperties props, Clock clock) {
        this.users = users;
        this.orders = orders;
        this.sessions = sessions;
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public void requestDeletion(AuthUser auth) {
        users.findById(auth.id()).ifPresent(u -> {
            if (u.getDeletionRequestedAt() == null) u.setDeletionRequestedAt(clock.instant());
        });
    }

    /** Runs every hour: purge old addresses and process deletion requests with no open order. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    @Transactional
    public void applyRetention() {
        var cutoff = clock.instant().minus(props.addressRetentionDays(), ChronoUnit.DAYS);
        orders.findByClosedAtBeforeAndAddressPurgedFalse(cutoff).forEach(Order::purgeAddress);

        for (User user : users.findByDeletionRequestedAtIsNotNullAndAnonymizedFalse()) {
            if (orders.existsByCustomerIdAndStatusIn(user.getId(), OPEN)) continue;
            orders.findByCustomerIdOrderByCreatedAtDesc(user.getId()).forEach(Order::purgeAddress);
            user.setEmail("deleted-" + user.getId() + "@removed.invalid");
            user.setFullName("Deleted customer");
            user.setPhone(null);
            user.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
            user.setEnabled(false);
            user.setAnonymized(true);
            sessions.deleteByUserId(user.getId());
            log.info("Account anonymized: userId={}", user.getId());
        }
        sessions.deleteExpired(clock.instant());
    }
}
