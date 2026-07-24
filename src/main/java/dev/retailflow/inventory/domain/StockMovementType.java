package dev.retailflow.inventory.domain;

public enum StockMovementType {
    RECEIPT,
    WRITE_OFF,
    TRANSFER_IN,
    TRANSFER_OUT,
    RESERVED,
    RELEASED,
    RESERVATION_COMMITTED
}

