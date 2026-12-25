package io.github.ansonrock777.payments.merchant;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MerchantRepository {

    private final JdbcClient jdbc;

    MerchantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Merchant> findByApiKeyHash(String hash) {
        return jdbc.sql("SELECT id, name FROM merchants WHERE api_key_hash = :hash")
                .param("hash", hash)
                .query((rs, n) -> new Merchant(rs.getLong("id"), rs.getString("name")))
                .optional();
    }

    public boolean hasWebhook(long id) {
        return jdbc.sql("SELECT webhook_url IS NOT NULL FROM merchants WHERE id = :id")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    public long ledgerAccountId(long id) {
        return jdbc.sql("SELECT ledger_account_id FROM merchants WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
    }

    /** {@code oldSecret} is null unless a replaced secret is still being used next to the new one. */
    record StoredWebhook(String url, byte[] secret, byte[] oldSecret) {}

    StoredWebhook webhook(long id, OffsetDateTime now) {
        return jdbc.sql("""
                        SELECT webhook_url, signing_secret,
                               CASE WHEN old_secret_until > :now THEN old_signing_secret END AS old_secret
                        FROM merchants WHERE id = :id
                        """)
                .param("id", id)
                .param("now", now)
                .query((rs, n) -> new StoredWebhook(
                        rs.getString("webhook_url"), rs.getBytes("signing_secret"), rs.getBytes("old_secret")))
                .single();
    }

    /** The old key stops working the moment this commits. */
    boolean replaceApiKey(long id, String newHash) {
        return jdbc.sql("UPDATE merchants SET api_key_hash = :hash WHERE id = :id")
                        .param("hash", newHash)
                        .param("id", id)
                        .update()
                == 1;
    }

    boolean replaceSigningSecret(long id, byte[] newSecret, OffsetDateTime oldUntil) {
        return jdbc.sql("""
                        UPDATE merchants SET old_signing_secret = signing_secret, old_secret_until = :until,
                                             signing_secret = :secret
                        WHERE id = :id
                        """)
                        .param("until", oldUntil)
                        .param("secret", newSecret)
                        .param("id", id)
                        .update()
                == 1;
    }

    long insert(String name, String apiKeyHash, String webhookUrl, byte[] signingSecret, long ledgerAccountId) {
        return jdbc.sql("""
                        INSERT INTO merchants (name, api_key_hash, webhook_url, signing_secret, ledger_account_id)
                        VALUES (:name, :hash, :url, :secret, :account) RETURNING id
                        """)
                .param("name", name)
                .param("hash", apiKeyHash)
                .param("url", webhookUrl)
                .param("secret", signingSecret)
                .param("account", ledgerAccountId)
                .query(Long.class)
                .single();
    }
}
