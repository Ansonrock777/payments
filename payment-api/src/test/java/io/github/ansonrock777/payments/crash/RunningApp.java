package io.github.ansonrock777.payments.crash;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.PaymentFixtures;
import io.github.ansonrock777.payments.support.PaymentFixtures.Shop;
import io.github.ansonrock777.payments.support.PostgresTestDatabase;
import io.github.ansonrock777.payments.support.ShopClient.Answer;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** The real jar in its own process, so a crash kills everything at once, like a power cut. */
class RunningApp implements AutoCloseable {

    static final String BANK_SECRET = "only-for-tests-and-not-a-real-secret";

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Process process;
    private final Path log;
    private final String url;

    /**
     * A port that stays free until the app starts and restarts. Port 0 would give one that the system may
     * hand to any other program a moment later. It never does that with these low ones.
     */
    static int freePort() {
        while (true) {
            int port = ThreadLocalRandom.current().nextInt(20_000, 30_000);
            try (ServerSocket s = new ServerSocket(port)) {
                return s.getLocalPort();
            } catch (IOException taken) {
                // try another one
            }
        }
    }

    /** @param crashAt for example "after-bank:CAPTURE", or null for a healthy app */
    RunningApp(
            PostgreSQLContainer postgres, int port, String bankUrl, String ledgerUrl, String crashAt, String... extra)
            throws Exception {
        url = "http://localhost:" + port;
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Djdk.net.unixdomain.tmpdir=" + Path.of("target").toAbsolutePath(),
                "-jar",
                System.getProperty("payment.jar"),
                "--server.port=" + port,
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.password=" + PostgresTestDatabase.APP_PASSWORD,
                "--spring.flyway.user=" + postgres.getUsername(),
                "--spring.flyway.password=" + postgres.getPassword(),
                "--payments.staff.password=" + PaymentFixtures.STAFF_PASSWORD,
                "--payments.secrets-key=" + "A".repeat(43) + "=",
                "--payments.bank.url=" + bankUrl,
                "--payments.bank.callback-secret=" + BANK_SECRET,
                "--payments.ledger.url=" + ledgerUrl,
                "--payments.ledger.password=x",
                // Everything a little faster than in real life.
                "--payments.http.connect-timeout=500ms",
                "--payments.http.read-timeout=500ms",
                "--payments.jobs.lease=3s",
                "--payments.jobs.reload-every=1s",
                "--payments.recovery.check-after=1500ms",
                "--payments.end-of-day.cron=-"));
        for (String option : extra) {
            // Spring joins an option that is given twice with a comma, so the first one has to go.
            command.removeIf(c -> c.startsWith(option.substring(0, option.indexOf('=') + 1)));
            command.add(option);
        }
        if (crashAt != null) {
            command.add("--spring.profiles.active=fault-test");
            command.add("--payments.crash.at=" + crashAt);
        }
        // An empty folder, so the app can never find the real .env file.
        Path folder = Files.createTempDirectory("payments-crash-");
        log = folder.resolve("app.log");
        process = new ProcessBuilder(command)
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        for (int i = 0; i < 600 && process.isAlive(); i++) {
            try {
                if (http.send(request("/actuator/health").build(), HttpResponse.BodyHandlers.ofString())
                                .statusCode()
                        == 200) {
                    return;
                }
            } catch (IOException notYet) {
                // still starting
            }
            Thread.sleep(100);
        }
        process.destroyForcibly();
        List<String> lines = Files.readAllLines(log);
        throw new IllegalStateException("the app did not start:\n"
                + String.join("\n", lines.subList(Math.max(0, lines.size() - 15), lines.size())));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(20));
    }

    Shop newShop(String webhookUrl) throws Exception {
        String login = Base64.getEncoder()
                .encodeToString((PaymentFixtures.STAFF + ":" + PaymentFixtures.STAFF_PASSWORD)
                        .getBytes(StandardCharsets.UTF_8));
        var response = http.send(
                request("/admin/merchants")
                        .header("Authorization", "Basic " + login)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"Shop\",\"webhookUrl\":\"%s\",\"ledgerAccountId\":7}"
                                        .formatted(webhookUrl)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        var shop = new JsonMapper().readTree(response.body());
        return new Shop(
                shop.get("id").asLong(),
                shop.get("apiKey").asString(),
                shop.get("signingSecret").asString());
    }

    /** Throws an IOException if the app dies while we wait, as a real shop would see it. */
    Answer pay(Shop shop, String key, String token) throws IOException, InterruptedException {
        return post(
                shop,
                "/payments",
                key,
                "{\"amountPaise\":49900,\"customerToken\":\"%s\",\"reference\":\"order-1\"}".formatted(token));
    }

    Answer act(Shop shop, String id, String action, String key) throws IOException, InterruptedException {
        return post(shop, "/payments/" + id + "/" + action, key, "");
    }

    Answer read(Shop shop, String id) throws IOException, InterruptedException {
        return answer(request("/payments/" + id).header("Authorization", "Bearer " + shop.apiKey()));
    }

    private Answer post(Shop shop, String path, String key, String body) throws IOException, InterruptedException {
        return answer(request(path)
                .header("Authorization", "Bearer " + shop.apiKey())
                .header("Idempotency-Key", key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private Answer answer(HttpRequest.Builder request) throws IOException, InterruptedException {
        var r = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Answer(
                r.statusCode(),
                r.body(),
                r.headers().firstValue("Idempotent-Replayed").isPresent(),
                r.headers().firstValue("Retry-After").orElse(null));
    }

    int waitForExit() throws InterruptedException {
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            throw new AssertionError("the app should have crashed, but it is still running");
        }
        return process.exitValue();
    }

    /** Pulls the plug. */
    @Override
    public void close() throws InterruptedException {
        process.destroyForcibly().waitFor();
    }
}
