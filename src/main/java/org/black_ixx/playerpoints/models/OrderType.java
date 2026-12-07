package org.black_ixx.playerpoints.models;

/**
 * The two directions a points order can take.
 */
public enum OrderType {

    /**
     * The order owner pays Vault money to receive points.
     */
    BUY_POINTS,
    /**
     * The order owner gives points to receive Vault money.
     */
    SELL_POINTS;

    public static OrderType fromDatabase(String value) {
        if (value == null)
            return BUY_POINTS;

        try {
            return OrderType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return BUY_POINTS;
        }
    }

    public boolean isBuyPoints() {
        return this == BUY_POINTS;
    }

}
