package io.github.ansonrock777.payments.merchant;

import io.github.ansonrock777.payments.audit.AuditLog;
import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.security.SecretBox;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MerchantService {

    /** The two secrets are shown to staff this once. After that nobody can read the API key again. */
    public record NewMerchant(long id, String name, String apiKey, String signingSecret) {}

    private static final int SECRET_BYTES = 32;

    private final MerchantRepository merchants;
    private final SecretBox secrets;
    private final AuditLog audit;

    MerchantService(MerchantRepository merchants, SecretBox secrets, AuditLog audit) {
        this.merchants = merchants;
        this.secrets = secrets;
        this.audit = audit;
    }

    @Transactional
    public NewMerchant create(String staff, String name, String webhookUrl, long ledgerAccountId) {
        String apiKey = Crypto.randomId("shop_", SECRET_BYTES);
        String signingSecret = Crypto.randomId("whsec_", SECRET_BYTES);
        // SHA-256 is enough because the key is random. Slow hashes such as BCrypt protect passwords
        // that people choose and others can guess, and would slow down every request.
        long id = merchants.insert(
                name, Crypto.sha256Hex(apiKey), webhookUrl, secrets.lock(signingSecret), ledgerAccountId);
        audit.record(staff, "CREATE_MERCHANT", "merchant", id);
        return new NewMerchant(id, name, apiKey, signingSecret);
    }
}
