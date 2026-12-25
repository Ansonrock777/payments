-- V7 (M3.7): staff can replace a leaked API key (the old one stops at once) or a webhook secret (the old
-- one is used next to the new one for a while, so the shop has time to change over).

ALTER TABLE merchants
    ADD COLUMN old_signing_secret BYTEA,
    ADD COLUMN old_secret_until   TIMESTAMPTZ,
    ADD CHECK ((old_signing_secret IS NULL) = (old_secret_until IS NULL));

GRANT UPDATE (api_key_hash, signing_secret, old_signing_secret, old_secret_until) ON merchants TO payments_app;
