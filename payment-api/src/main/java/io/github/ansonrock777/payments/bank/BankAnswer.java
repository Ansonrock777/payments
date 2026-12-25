package io.github.ansonrock777.payments.bank;

/** What we know after talking to the bank. Only {@link Known} may end a waiting state. */
public sealed interface BankAnswer {

    /** The bank decided. */
    record Known(boolean approved, String bankPaymentId, String reference, String reason) implements BankAnswer {}

    /** A timeout, an error or half an answer. The customer may or may not have been charged. */
    record Unknown() implements BankAnswer {}

    /** Asked for the status, the bank says it never saw this key. Not a refusal: the request got lost. */
    record NeverSeen() implements BankAnswer {}
}
