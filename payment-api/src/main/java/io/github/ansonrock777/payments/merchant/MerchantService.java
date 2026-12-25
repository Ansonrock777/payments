package io.github.ansonrock777.payments.merchant;

import io.github.ansonrock777.payments.audit.AuditLog;
import io.github.ansonrock777.payments.common.ApiProblem;
import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.security.SecretBox;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MerchantService {

    /** The two secrets are shown to staff this once. After that nobody can read the API key again. */
    public record NewMerchant(long id, String name, String apiKey, String signingSecret) {}

    /** Where to send a shop its messages, and the secrets to sign them with (newest first). */
    public record WebhookTarget(String url, List<String> secrets) {}

    private static final int SECRET_BYTES = 32;

    private final MerchantRepository merchants;
    private final SecretBox secrets;
    private final AuditLog audit;
    private final Clock clock;
    private final Duration secretOverlap;

    MerchantService(
            MerchantRepository merchants,
            SecretBox secrets,
            AuditLog audit,
            Clock clock,
            @Value("${payments.webhook.old-secret-for}") Duration secretOverlap) {
        this.merchants = merchants;
        this.secrets = secrets;
        this.audit = audit;
        this.clock = clock;
        this.secretOverlap = secretOverlap;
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

    /** For a leaked key. There is no overlap: whoever has the old key could still charge customers. */
    @Transactional
    public String replaceApiKey(String staff, long id) {
        String apiKey = Crypto.randomId("shop_", SECRET_BYTES);
        if (!merchants.replaceApiKey(id, Crypto.sha256Hex(apiKey))) {
            throw ApiProblem.notFound("There is no such shop.");
        }
        audit.record(staff, "REPLACE_API_KEY", "merchant", id);
        return apiKey;
    }

    /** For some hours both secrets sign, so messages keep arriving while the shop changes over. */
    @Transactional
    public String replaceSigningSecret(String staff, long id) {
        String secret = Crypto.randomId("whsec_", SECRET_BYTES);
        if (!merchants.replaceSigningSecret(id, secrets.lock(secret), now().plus(secretOverlap))) {
            throw ApiProblem.notFound("There is no such shop.");
        }
        audit.record(staff, "REPLACE_SIGNING_SECRET", "merchant", id);
        return secret;
    }

    public WebhookTarget webhookTarget(long id) {
        var stored = merchants.webhook(id, now());
        return new WebhookTarget(
                stored.url(),
                Stream.of(stored.secret(), stored.oldSecret())
                        .filter(Objects::nonNull)
                        .map(secrets::open)
                        .toList());
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }
}
