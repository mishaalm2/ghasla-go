package com.ghaslago.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** One driver leg of an order: pickup (door to laundry) or return (laundry to door). */
@Entity
@Table(name = "trips")
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TripLeg leg;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TripStatus status;

    @Column(name = "failure_reason", length = 200)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "custody_at")
    private Instant custodyAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    private long version;

    protected Trip() {
    }

    public Trip(Order order, TripLeg leg, User driver) {
        this.order = order;
        this.leg = leg;
        this.driver = driver;
        this.status = TripStatus.ASSIGNED;
        this.createdAt = Instant.now();
    }

    public void takeCustody() {
        this.status = TripStatus.IN_CUSTODY;
        this.custodyAt = Instant.now();
    }

    public void close(TripStatus finalStatus, String reason) {
        this.status = finalStatus;
        this.failureReason = reason;
        this.closedAt = Instant.now();
    }

    public void markReturningToLaundry(String reason) {
        this.status = TripStatus.RETURNING_TO_LAUNDRY;
        this.failureReason = reason;
    }

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public TripLeg getLeg() { return leg; }
    public User getDriver() { return driver; }
    public TripStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCustodyAt() { return custodyAt; }
    public Instant getClosedAt() { return closedAt; }
}
