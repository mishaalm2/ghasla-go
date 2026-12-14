package com.ghaslago.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A pickup window offered by one provider, e.g. 6 to 8 p.m. with room for N orders. */
@Entity
@Table(name = "pickup_slots",
        uniqueConstraints = @UniqueConstraint(name = "uk_slot_provider_start", columnNames = {"provider_id", "starts_at"}))
public class PickupSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private Provider provider;

    /** Local Jeddah time (Asia/Riyadh). */
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Column(nullable = false)
    private int capacity;

    /** Number of reserved places; changed only with conditional UPDATE statements (atomic). */
    @Column(nullable = false)
    private int booked;

    protected PickupSlot() {
    }

    public PickupSlot(Provider provider, LocalDateTime startsAt, LocalDateTime endsAt, int capacity) {
        this.provider = provider;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.capacity = capacity;
    }

    public Long getId() { return id; }
    public Provider getProvider() { return provider; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public int getCapacity() { return capacity; }
    public int getBooked() { return booked; }
    public int remaining() { return Math.max(0, capacity - booked); }
}
