package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.OrderEventRepository;
import com.ghaslago.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Writes the custody history and recognises retried requests (FR-11, NFR-04). */
@Component
public class EventRecorder {

    private static final Logger log = LoggerFactory.getLogger(EventRecorder.class);

    private final OrderEventRepository events;

    public EventRecorder(OrderEventRepository events) {
        this.events = events;
    }

    /**
     * True when this exact action was already saved, so the earlier result should be returned.
     * Reusing an ID for a different order, user or action is rejected.
     * Call after locking the order row.
     */
    public boolean isReplay(String eventId, Order order, User actor, EventType... expected) {
        return events.findByEventId(eventId).map(e -> {
            boolean same = e.getOrder().getId().equals(order.getId())
                    && e.getActor() != null && e.getActor().getId().equals(actor.getId())
                    && Arrays.asList(expected).contains(e.getType());
            if (!same) {
                throw ApiException.conflict("EVENT_ID_REUSED", "This event ID belongs to a different action.");
            }
            log.info("Duplicate request ignored: eventId={} order={}", eventId, order.getReference());
            return true;
        }).orElse(false);
    }

    public void record(String eventId, Order order, Trip trip, EventType type, User actor,
                       List<String> tags, OrderStatus from, String note) {
        String id = eventId != null ? eventId : UUID.randomUUID().toString();
        events.save(new OrderEvent(id, order, trip, type, actor,
                tags == null ? null : String.join(",", tags), from, order.getStatus(), note));
        // Only identifiers and states are logged: never addresses or return codes (NFR-03).
        log.info("Event saved: type={} order={} eventId={} state={}", type, order.getReference(), id, order.getStatus());
    }
}
