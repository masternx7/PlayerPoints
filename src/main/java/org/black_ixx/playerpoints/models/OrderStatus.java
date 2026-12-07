package org.black_ixx.playerpoints.models;

public enum OrderStatus {

    ACTIVE,
    FILLED,
    CANCELLED,
    EXPIRED;

    public static OrderStatus fromDatabase(String value) {
        if (value == null)
            return ACTIVE;

        try {
            return OrderStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

}
