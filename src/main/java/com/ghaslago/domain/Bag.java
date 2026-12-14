package com.ghaslago.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** One laundry bag sealed with a unique tag. The same tag is kept through cleaning (FR-07). */
@Entity
@Table(name = "bags")
public class Bag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(nullable = false, unique = true, length = 20)
    private String tag;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Bag() {
    }

    public Bag(Order order, String tag) {
        this.order = order;
        this.tag = tag;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public String getTag() { return tag; }
    public Instant getCreatedAt() { return createdAt; }
}
