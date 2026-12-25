package io.github.ansonrock777.payments.merchant;

/** A shop, once its API key has been checked. Holds no secrets. */
public record Merchant(long id, String name) {}
