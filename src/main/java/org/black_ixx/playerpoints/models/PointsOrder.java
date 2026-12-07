package org.black_ixx.playerpoints.models;

import java.util.UUID;

/**
 * An immutable snapshot of a points order.
 *
 * <p>The order stores the total amount of money and points being traded. The
 * rate per point is derived from those two values and never entered directly.</p>
 */
public final class PointsOrder {

    private final long id;
    private final UUID ownerId;
    private final String ownerName;
    private final OrderType type;
    private final int originalPoints;
    private final int remainingPoints;
    private final double money;
    private final double pricePerPoint;
    private final double remainingMoney;
    private final long createdAt;
    private final long expiresAt;
    private final OrderStatus status;
    private final boolean refunded;

    public PointsOrder(long id, UUID ownerId, String ownerName, OrderType type, int originalPoints,
                       int remainingPoints, double money, double pricePerPoint, double remainingMoney,
                       long createdAt, long expiresAt, OrderStatus status, boolean refunded) {
        this.id = id;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.type = type;
        this.originalPoints = originalPoints;
        this.remainingPoints = remainingPoints;
        this.money = money;
        this.pricePerPoint = pricePerPoint;
        this.remainingMoney = remainingMoney;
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

    /**
     * @return the total amount of Vault money being traded by this order
     */
    public double getMoney() {
        return this.money;
    }

    /**
     * @return the rate per point, derived from the total money and points
     */
    public double getPricePerPoint() {
        return this.pricePerPoint;
    }

    /**
     * @return the amount of Vault money still being traded
     */
    public double getRemainingMoney() {
        return this.remainingMoney;
    }

    /**
     * @return alias for {@link #getRemainingMoney()}
     */
    public double getEscrow() {
        return this.remainingMoney;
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
        return this.remainingMoney;
    }

    public PointsOrder withId(long newId) {
        return new PointsOrder(newId, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.money, this.pricePerPoint, this.remainingMoney, this.createdAt,
                this.expiresAt, this.status, this.refunded);
    }

    public PointsOrder withState(int newRemainingPoints, double newRemainingMoney, OrderStatus newStatus) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                newRemainingPoints, this.money, this.pricePerPoint, newRemainingMoney, this.createdAt,
                this.expiresAt, newStatus, this.refunded);
    }

    public PointsOrder withStatus(OrderStatus newStatus) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.money, this.pricePerPoint, this.remainingMoney, this.createdAt,
                this.expiresAt, newStatus, this.refunded);
    }

    public PointsOrder withRefunded(boolean newRefunded) {
        return new PointsOrder(this.id, this.ownerId, this.ownerName, this.type, this.originalPoints,
                this.remainingPoints, this.money, this.pricePerPoint, this.remainingMoney, this.createdAt,
                this.expiresAt, this.status, newRefunded);
    }

}
