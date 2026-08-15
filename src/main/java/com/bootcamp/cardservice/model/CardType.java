package com.bootcamp.cardservice.model;

/** Tipo de tarjeta (D8, Fase III): CREDIT tiene limite y saldo propio; DEBIT esta asociada a una
 * cuenta de account-service y no tiene saldo propio, cada compra debita la cuenta real. */
public enum CardType {
    CREDIT,
    DEBIT
}
