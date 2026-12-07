package com.gestionfinanzas.backend.transaction;

/** Origen del dinero de un movimiento. */
public enum TransactionSource {
    /** Dinero físico, registrado a mano. */
    CASH,
    /** Movimiento importado de una cuenta bancaria vinculada. */
    BANK
}
