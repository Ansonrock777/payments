package io.github.ansonrock777.payments.merchant;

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
