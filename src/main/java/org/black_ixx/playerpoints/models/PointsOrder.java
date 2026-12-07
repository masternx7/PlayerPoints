package org.black_ixx.playerpoints.models;

import java.util.UUID;

/**
 * An immutable snapshot of a points order.
 */
public final class PointsOrder {

    private final long id;
    private final UUID ownerId;
    private final String ownerName;
    private final OrderType type;
    private final int originalPoints;
    private final int remainingPoints;
    private final double pricePerPoint;
    private final double escrow;
    private final long createdAt;
    private final long expiresAt;
    private final OrderStatus status;
    private final boolean refunded;

    public PointsOrder(long id, UUID ownerId, String ownerName, OrderType type, int originalPoints,
                       int remainingPoints, double pricePerPoint, double escrow, long createdAt,
                       long expiresAt, OrderStatus status, boolean refunded) {
        this.id = id;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.type = type;
        this.originalPoints = originalPoints;
        this.remainingPoints = remainingPoints;
        this.pricePerPoint = pricePerPoint;
        this.escrow = escrow;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.status = status;
        this.refunded = refunded;
    }

    public long getId() {
        return this.id;
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    public String getOwnerName() {
        return this.ownerName;
    }

    public OrderType getType() {
        return this.type;
    }

    public int getOriginalPoints() {
        return this.originalPoints;
    }

    public int getRemainingPoints() {
        return this.remainingPoints;
    }

    public double getPricePerPoint() {
        return this.pricePerPoint;
    }

    public double getEscrow() {
        return this.escrow;
    }

    public long getCreatedAt() {
        return this.createdAt;
    }

    public long getExpiresAt() {
        return this.expiresAt;
    }

    public OrderStatus getStatus() {
        return this.status;
    }

    public boolean isRefunded() {
        return this.refunded;
    }

    public int getFilledPoints() {
        return this.originalPoints - this.remainingPoints;
    }

    public boolean hasRemaining() {
        return this.status == OrderStatus.ACTIVE && this.remainingPoints > 0;
    }

    public boolean isExpired() {
        return this.expiresAt <= System.currentTimeMillis();
    }

    public boolean isAvailable() {
        return this.hasRemaining() && !this.isExpired();
    }

    public double getRemainingValue() {
        return this.remainingPoints * this.pricePerPoint;
    }

    public PointsOrder withId(long newId) {
        return new PointsOrder(newId, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.pricePerPoint, this.escrow, this.createdAt, this.expiresAt,
                this.status, this.refunded);
    }

    public PointsOrder withState(int newRemainingPoints, double newEscrow, OrderStatus newStatus) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                newRemainingPoints, this.pricePerPoint, newEscrow, this.createdAt, this.expiresAt,
                newStatus, this.refunded);
    }

    public PointsOrder withStatus(OrderStatus newStatus) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.pricePerPoint, this.escrow, this.createdAt, this.expiresAt,
                newStatus, this.refunded);
    }

    public PointsOrder withRefunded(boolean newRefunded) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.pricePerPoint, this.escrow, this.createdAt, this.expiresAt,
                this.status, newRefunded);
    }

}
