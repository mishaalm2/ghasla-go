package com.ghaslago.domain;

import com.ghaslago.security.crypto.EncryptedStringConverter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders",
        uniqueConstraints = @UniqueConstraint(name = "uk_order_customer_request", columnNames = {"customer_id", "request_id"}))
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public order reference, e.g. GG-7K3M9Q. Validated by format before any lookup. */
    @Column(nullable = false, unique = true, length = 12)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    /** Fixed after booking (FR-04). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private Provider provider;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private PickupSlot slot;

    /** Street and building number, encrypted at rest; null once purged (retention policy). */
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "address_enc", length = 512)
    private String addressLine;

    @Column(nullable = false, length = 60)
    private String district;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "notes_enc", length = 512)
    private String notes;

    @Column(name = "bag_count", nullable = false)
    private int bagCount;

    /** Price snapshot taken at booking so later listing changes do not affect the order. */
    @Column(name = "price_per_bag", nullable = false, precision = 8, scale = 2)
    private BigDecimal pricePerBag;

    @Column(name = "total_sar", nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    /** Six-digit return code, encrypted; shown only to the customer (FR-08). */
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "return_code_enc", length = 255)
    private String returnCode;

    @Column(name = "code_failed_attempts", nullable = false)
    private int codeFailedAttempts;

    @Column(name = "code_locked", nullable = false)
    private boolean codeLocked;

    @Column(name = "cash_collected", nullable = false)
    private boolean cashCollected;

    /** Set when a driver or laundry reports a mismatch; blocks handoffs until dispatch resolves it (FR-10). */
    @Column(name = "hold_reason", length = 300)
    private String holdReason;

    /** Client generated idempotency key: repeated submissions return the original order. */
    @Column(name = "request_id", nullable = false, length = 64)
    private String requestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "address_purged", nullable = false)
    private boolean addressPurged;

    @Version
    private long version;

    protected Order() {
    }

    public Order(String reference, User customer, Provider provider, PickupSlot slot, String addressLine,
                 String district, String notes, int bagCount, BigDecimal pricePerBag, String requestId) {
        this.reference = reference;
        this.customer = customer;
        this.provider = provider;
        this.slot = slot;
        this.addressLine = addressLine;
        this.district = district;
        this.notes = notes;
        this.bagCount = bagCount;
        this.pricePerBag = pricePerBag;
        this.total = pricePerBag.multiply(BigDecimal.valueOf(bagCount));
        this.requestId = requestId;
        this.status = OrderStatus.BOOKED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /** Moves the order through the state machine; throws if the transition is not allowed. */
    public void moveTo(OrderStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Cannot move order from " + status + " to " + next);
        }
        this.status = next;
        this.updatedAt = Instant.now();
        if (next.isClosed()) {
            this.closedAt = this.updatedAt;
        }
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public User getCustomer() { return customer; }
    public Provider getProvider() { return provider; }
    public PickupSlot getSlot() { return slot; }
    public void setSlot(PickupSlot slot) { this.slot = slot; this.updatedAt = Instant.now(); }
    public String getAddressLine() { return addressLine; }
    public String getDistrict() { return district; }
    public String getNotes() { return notes; }
    public int getBagCount() { return bagCount; }
    public BigDecimal getPricePerBag() { return pricePerBag; }
    public BigDecimal getTotal() { return total; }
    public OrderStatus getStatus() { return status; }
    public String getReturnCode() { return returnCode; }
    public void setReturnCode(String returnCode) { this.returnCode = returnCode; }
    public int getCodeFailedAttempts() { return codeFailedAttempts; }
    public void setCodeFailedAttempts(int n) { this.codeFailedAttempts = n; }
    public boolean isCodeLocked() { return codeLocked; }
    public void setCodeLocked(boolean codeLocked) { this.codeLocked = codeLocked; }
    public boolean isCashCollected() { return cashCollected; }
    public void setCashCollected(boolean cashCollected) { this.cashCollected = cashCollected; }
    public String getHoldReason() { return holdReason; }
    public void setHoldReason(String holdReason) { this.holdReason = holdReason; this.updatedAt = Instant.now(); }
    public String getRequestId() { return requestId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getClosedAt() { return closedAt; }
    public boolean isAddressPurged() { return addressPurged; }

    public void purgeAddress() {
        this.addressLine = null;
        this.notes = null;
        this.addressPurged = true;
    }
}
