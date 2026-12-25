package io.github.ansonrock777.payments.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.common.Signature;
import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.JobDriver;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.ShopClient;
import io.github.ansonrock777.payments.support.TestClock;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Our signature against a receiver that shares no code with us: the demo shop, in its own process. */
@IntegrationTest
class DemoShopTest {

    @Test
    void theDemoShopAcceptsOurMessagesAndRefusesForgedOnes(
            @Autowired PaymentFixtures fixtures,
            @Autowired ShopClient api,
            @Autowired JobDriver driver,
            @Autowired TestClock clock)
            throws Exception {
        clock.reset(); // the demo shop has a real clock
        int port;
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        URI hooks = URI.create("http://localhost:" + port + "/hooks");
        var shop = fixtures.newShop(hooks.toString());
        Path log = Path.of("target", "demo-shop.log");
        var builder = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-Djdk.net.unixdomain.tmpdir=" + Path.of("target").toAbsolutePath(),
                        "../demo-shop/DemoShop.java",
                        "listen")
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        builder.environment().put("SHOP_PORT", String.valueOf(port));
        builder.environment().put("SHOP_SECRET", shop.signingSecret());
        Process process = builder.start();
        try {
            for (int i = 0; i < 300 && !Files.readString(log).contains("listening"); i++) {
                Thread.sleep(100);
            }
            String id = api.authorised(shop);
            driver.runDue(id);
            assertThat(driver.one(id, "WEBHOOK").status()).isEqualTo("DONE");
            assertThat(Files.readString(log)).contains("NEW payment.authorised " + id);

            byte[] body = "{\"id\":\"evt_1\",\"type\":\"payment.captured\",\"paymentId\":\"pay_1\"}"
                    .getBytes(StandardCharsets.UTF_8);
            List<String> secret = List.of(shop.signingSecret());
            String good = Signature.header(secret, Instant.now(), body);
            assertThat(send(hooks, good, body)).isEqualTo(200);
            assertThat(send(hooks, good, body)).isEqualTo(200);
            assertThat(Files.readString(log)).containsOnlyOnce("NEW payment.captured pay_1");

            assertThat(send(hooks, null, body)).isEqualTo(400);
            assertThat(send(hooks, "nonsense", body)).isEqualTo(400);
            assertThat(send(hooks, Signature.header(List.of("whsec_wrong"), Instant.now(), body), body))
                    .isEqualTo(400);
            assertThat(send(hooks, good, "{\"id\":\"evt_2\"}".getBytes(StandardCharsets.UTF_8)))
                    .isEqualTo(400);
            assertThat(send(hooks, Signature.header(secret, Instant.now().minusSeconds(600), body), body))
                    .isEqualTo(400);
        } finally {
            process.destroyForcibly();
        }
    }

    private static int send(URI to, String signature, byte[] body) throws Exception {
        var request = HttpRequest.newBuilder(to).POST(HttpRequest.BodyPublishers.ofByteArray(body));
        if (signature != null) {
            request.header("Payments-Signature", signature);
        }
        return HttpClient.newHttpClient()
                .send(request.build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }
}
