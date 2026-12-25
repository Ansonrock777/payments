package io.github.ansonrock777.payments.support;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import tools.jackson.databind.json.JsonMapper;

/**
 * The real fake bank, as its own process. The network between the two apps is what this project is about,
 * so timeouts and broken connections in the tests are real ones.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeBankServer {

    @Bean(destroyMethod = "stop")
    Bank fakeBank() throws Exception {
        return new Bank();
    }

    @Bean
    DynamicPropertyRegistrar bankAddress(Bank bank) {
        return registry -> registry.add("payments.bank.url", bank::url);
    }

    /** How often the money of one payment really moved, as the bank sees it. */
    public record Counts(int authorised, int charged, int refunded, int voided) {}

    public record Callback(String signature, String body) {}

    public static class Bank {

        private final HttpClient http = HttpClient.newHttpClient();
        private final JsonMapper json = new JsonMapper();
        private final Process process;
        private final String url;

        Bank() throws Exception {
            this(List.of("--bank.hang=4s")); // longer than our own read timeout in tests (2 s)
        }

        /** For tests that start everything themselves. {@code extra} are more settings for the bank. */
        public Bank(List<String> extra) throws Exception {
            Path jar = Path.of(System.getProperty("fakebank.jar", "missing"));
            if (!Files.exists(jar)) {
                throw new IllegalStateException(
                        "No fake bank jar at " + jar + ". Build it first: .\\mvnw.cmd package -pl fake-bank");
            }
            int port;
            try (ServerSocket free = new ServerSocket(0)) {
                port = free.getLocalPort();
            }
            url = "http://localhost:" + port;
            Path log = Path.of("target", "fake-bank.log");
            List<String> command = new ArrayList<>(List.of(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-Djdk.net.unixdomain.tmpdir=" + Path.of("target").toAbsolutePath(),
                    "-jar",
                    jar.toString(),
                    "--server.port=" + port,
                    "--bank.stop-with-parent=true"));
            command.addAll(extra);
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile())
                    .start();
            for (int i = 0; i < 300; i++) {
                if (!process.isAlive()) {
                    break;
                }
                try {
                    if (send("GET", "/actuator/health").statusCode() == 200) {
                        return;
                    }
                } catch (IOException notYet) {
                    // still starting
                }
                Thread.sleep(100);
            }
            process.destroyForcibly();
            throw new IllegalStateException("The fake bank did not start, see " + log.toAbsolutePath());
        }

        public String url() {
            return url;
        }

        /** The next call with this bank key goes wrong like this. {@code fault} is a name from the bank's Fault. */
        public void plan(String bankKey, String fault) {
            must("POST", "/test/faults/" + bankKey + "/" + fault);
        }

        /** Lets a held answer go (DO_THEN_HOLD). */
        public void release(String bankKey) {
            must("POST", "/test/release/" + bankKey);
        }

        /** What the bank would send about this result: the signature and the exact body. */
        public Callback callback(String bankKey) {
            return json.readValue(must("GET", "/test/callbacks/" + bankKey), Callback.class);
        }

        public Counts counts(String paymentId) {
            return json.readValue(must("GET", "/test/counts/" + paymentId), Counts.class);
        }

        public void waitUntilCharged(String paymentId) {
            for (int i = 0; i < 1000; i++) {
                if (counts(paymentId).charged() > 0) {
                    return;
                }
                LockSupport.parkNanos(10_000_000);
            }
            throw new AssertionError(paymentId + " was never charged");
        }

        private String must(String method, String path) {
            try {
                HttpResponse<String> response = send(method, path);
                if (response.statusCode() >= 300) {
                    throw new IllegalStateException(path + " gave " + response.statusCode());
                }
                return response.body();
            } catch (IOException | InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        private HttpResponse<String> send(String method, String path) throws IOException, InterruptedException {
            return http.send(
                    HttpRequest.newBuilder(URI.create(url + path))
                            .method(method, HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        public void stop() {
            process.destroy();
        }
    }
}
