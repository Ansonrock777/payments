package io.github.ansonrock777.payments.webhook;

import io.github.ansonrock777.payments.common.OutgoingHttp;
import io.github.ansonrock777.payments.common.Signature;
import io.github.ansonrock777.payments.job.Job;
import io.github.ansonrock777.payments.job.JobHandler;
import io.github.ansonrock777.payments.job.JobType;
import io.github.ansonrock777.payments.merchant.MerchantService;
import io.github.ansonrock777.payments.payment.PaymentRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tells the shop what happened. Delivery is at least once and in no fixed order: if the shop's "OK" gets
 * lost, it hears the same event again. The event ID stays the same so the shop can notice.
 */
@Component
class WebhookJob implements JobHandler {

    private final PaymentRepository payments;
    private final MerchantService merchants;
    private final RestClient http;
    private final JsonMapper json;
    private final Clock clock;

    WebhookJob(
            PaymentRepository payments,
            MerchantService merchants,
            OutgoingHttp outgoing,
            JsonMapper json,
            Clock clock) {
        this.payments = payments;
        this.merchants = merchants;
        this.http = outgoing.client().build();
        this.json = json;
        this.clock = clock;
    }

    @Override
    public JobType type() {
        return JobType.WEBHOOK;
    }

    @Override
    public Outcome run(Job job) {
        var target = merchants.webhookTarget(payments.get(job.paymentId()).merchantId());
        // We sign and send exactly these bytes. Writing the JSON again could change them.
        byte[] body = json.readTree(job.data()).get("body").asString().getBytes(StandardCharsets.UTF_8);
        try {
            HttpStatusCode status = http.post()
                    .uri(URI.create(target.url()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Payments-Signature", Signature.header(target.secrets(), clock.instant(), body))
                    .body(body)
                    .exchange((request, response) -> response.getStatusCode());
            // A redirect is not a success, and we do not follow it.
            return status.is2xxSuccessful() ? new Done() : new Retry("The shop answered %d.".formatted(status.value()));
        } catch (ResourceAccessException e) {
            return new Retry("The shop's server did not answer.");
        }
    }
}
