package io.github.ansonrock777.payments.payment;

/** Why a payment moved. Kept in its history. */
public enum Cause {
    /** The shop asked, and the bank answered in the same request. */
    API,
    /** The bank told us. */
    CALLBACK,
    /** We asked the bank again after hearing nothing. */
    RECOVERY,
    /** The ledger refused the money, so we gave it back. */
    SAGA,
    /** The shop never captured it in time. */
    EXPIRY
}
