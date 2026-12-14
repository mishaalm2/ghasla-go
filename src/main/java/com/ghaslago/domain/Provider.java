package com.ghaslago.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/** A laundry that customers can choose: a partner shop or the Ghasla Go facility (FR-02). */
@Entity
@Table(name = "providers")
public class Provider {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProviderType type;

    @Column(name = "service_name", nullable = false, length = 80)
    private String service;

    /** Stored and rendered as plain text only (XSS prevention, Assignment 3 A1). */
    @Column(length = 500)
    private String description;

    @Column(name = "bag_limit", nullable = false)
    private int bagLimit;

    /** All-inclusive price per bag in SAR (pickup and return included). */
    @Column(name = "price_per_bag", nullable = false, precision = 8, scale = 2)
    private BigDecimal pricePerBag;

    @Column(name = "turnaround_hours", nullable = false)
    private int turnaroundHours;

    /** Public location of the shop, shown to drivers for the laundry leg. */
    @Column(nullable = false, length = 120)
    private String location;

    /** Approximate position, used only to show distance and map links. */
    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    /** Start hours of this laundry's two hour pickup windows, e.g. "8,11,14" (each laundry sets its own). */
    @Column(name = "pickup_hours", nullable = false, length = 60)
    private String pickupHours;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Provider() {
    }

    public Provider(String name, ProviderType type, String service, String description, int bagLimit,
                    BigDecimal pricePerBag, int turnaroundHours, String location,
                    double latitude, double longitude, String pickupHours) {
        this.name = name;
        this.type = type;
        this.service = service;
        this.description = description;
        this.bagLimit = bagLimit;
        this.pricePerBag = pricePerBag;
        this.turnaroundHours = turnaroundHours;
        this.location = location;
        this.latitude = BigDecimal.valueOf(latitude);
        this.longitude = BigDecimal.valueOf(longitude);
        this.pickupHours = pickupHours;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public ProviderType getType() { return type; }
    public String getService() { return service; }
    public void setService(String service) { this.service = service; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getBagLimit() { return bagLimit; }
    public void setBagLimit(int bagLimit) { this.bagLimit = bagLimit; }
    public BigDecimal getPricePerBag() { return pricePerBag; }
    public void setPricePerBag(BigDecimal pricePerBag) { this.pricePerBag = pricePerBag; }
    public int getTurnaroundHours() { return turnaroundHours; }
    public void setTurnaroundHours(int turnaroundHours) { this.turnaroundHours = turnaroundHours; }
    public String getLocation() { return location; }
    public BigDecimal getLatitude() { return latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public String getPickupHours() { return pickupHours; }
    public boolean isActive() { return active; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void touch() { this.updatedAt = Instant.now(); }
}
