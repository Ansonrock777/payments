package io.github.ansonrock777.fakebank;

/** How the bank can misbehave. A test picks one; it is never random by itself. */
public enum Fault {
    /** Says no. */
    REFUSE,
    /** Does nothing, then never answers. */
    TIMEOUT,
    /** Does the work (the customer is charged), then never answers. The nastiest one. */
    DO_THEN_TIMEOUT,
    /** Does nothing and answers 500. */
    ERROR,
    /** Does the work, starts a "200 OK" and cuts the line in the middle of the body. */
    DO_THEN_CUT,
    /** Does the work and keeps the answer back until the test releases it: slow, not dead. */
    DO_THEN_HOLD
}
