package io.github.ansonrock777.payments.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.ansonrock777.payments.job.JobRepository;
import io.github.ansonrock777.payments.job.JobWorker;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** A small pretend ledger, a pretend shop server, a clock and a way to run jobs by hand. */
@TestConfiguration(proxyBeanMethods = false)
public class Stubs {

    @Bean
    @Primary
    TestClock testClock() {
        return new TestClock();
    }

    @Bean(destroyMethod = "stop")
    ShopServer shopServer() throws IOException {
        return new ShopServer();
    }

    /** Left out when a test uses the real ledger. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class PretendLedger {

        @Bean(destroyMethod = "stop")
        Ledger ledger() throws IOException {
            return new Ledger();
        }

        @Bean
        DynamicPropertyRegistrar ledgerAddress(Ledger ledger) {
            return registry -> registry.add("payments.ledger.url", ledger::url);
        }
    }

    @Bean
    JobDriver jobDriver(JobRepository jobs, JobWorker worker, TestClock clock, JdbcClient jdbc) {
        return new JobDriver(jobs, worker, clock, jdbc);
    }

    public record Request(String path, String signature, String authorization, String key, byte[] body) {

        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    abstract static class Server {

        private final HttpServer server;

        Server() throws IOException {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", exchange -> {
                var h = exchange.getRequestHeaders();
                handle(
                        exchange,
                        new Request(
                                exchange.getRequestURI().getPath(),
                                h.getFirst("Payments-Signature"),
                                h.getFirst("Authorization"),
                                h.getFirst("Idempotency-Key"),
                                exchange.getRequestBody().readAllBytes()));
            });
            server.start();
        }

        abstract void handle(HttpExchange exchange, Request request) throws IOException;

        public String url() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        public void stop() {
            server.stop(0);
        }

        static void reply(HttpExchange exchange, int status, String type, String body) throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }
    }

    /** Remembers entries by key like the real one. {@link #next} makes it misbehave until {@link #heal}. */
    public static class Ledger extends Server {

        /** The number that every uploaded file gets. */
        public static final long STATEMENT = 77;

        private final Map<String, String> entries = new LinkedHashMap<>();
        private final List<String> uploads = new CopyOnWriteArrayList<>();
        private volatile Integer status;
        private volatile String type;
        private volatile String retryAfter;
        private volatile int failOneIn;
        private final AtomicInteger calls = new AtomicInteger();

        public Ledger() throws IOException {}

        /** 0 means: no answer at all, as if it were switched off. */
        public void next(int badStatus) {
            next(badStatus, "application/problem+json", null);
        }

        public void next(int badStatus, String contentType, String retryAfterHeader) {
            type = contentType;
            retryAfter = retryAfterHeader;
            status = badStatus;
        }

        /** For the long run: every n-th call gets a 500, half of them after the entry was written. */
        public void failOneIn(int n) {
            failOneIn = n;
        }

        public void heal() {
            status = null;
        }

        /** Every entry of this payment, for example "/deposits". */
        public synchronized List<String> entries(String paymentId) {
            return entries.entrySet().stream()
                    .filter(e -> e.getKey().startsWith(paymentId + ":"))
                    .map(Map.Entry::getValue)
                    .toList();
        }

        /** The uploaded files, each with the text around it that a file upload has. */
        public List<String> uploads() {
            return uploads;
        }

        @Override
        void handle(HttpExchange exchange, Request request) throws IOException {
            Integer bad = status;
            if (bad != null) {
                if (bad == 0) {
                    exchange.close();
                    return;
                }
                if (retryAfter != null) {
                    exchange.getResponseHeaders().set("Retry-After", retryAfter);
                }
                reply(exchange, bad, type, "{\"title\":\"No\",\"detail\":\"Account 7 does not exist.\"}");
                return;
            }
            if (request.path().equals("/statements")) {
                uploads.add(request.text());
                reply(exchange, 201, "application/json", "{\"id\": " + STATEMENT + ", \"lineCount\": 1}");
                return;
            }
            if (request.path().equals("/reconciliations")) {
                String result = "{\"runId\": 1, \"statementId\": 77, \"matched\": 1, \"suggested\": 0, \"breaks\": 0}";
                reply(exchange, request.text().contains("77") ? 201 : 404, "application/json", result);
                return;
            }
            int call = calls.incrementAndGet();
            boolean fail = failOneIn > 0 && call % failOneIn == 0;
            if (fail && call % 2 == 0) {
                reply(exchange, 500, "text/plain", "");
                return;
            }
            boolean isNew;
            synchronized (this) {
                isNew = entries.putIfAbsent(request.key(), request.path()) == null;
            }
            reply(exchange, fail ? 500 : isNew ? 201 : 200, "application/json", "{}");
        }
    }

    /** Receives webhooks at /&lt;any name&gt; and answers what the test wants. */
    public static class ShopServer extends Server {

        private final List<Request> received = new CopyOnWriteArrayList<>();
        private volatile int status = 200;

        public ShopServer() throws IOException {}

        public void answer(int newStatus) {
            status = newStatus;
        }

        public List<Request> received(String path) {
            return received.stream().filter(r -> r.path().equals(path)).toList();
        }

        @Override
        void handle(HttpExchange exchange, Request request) throws IOException {
            received.add(request);
            if (status / 100 == 3) {
                exchange.getResponseHeaders().set("Location", url() + "/redirected");
            }
            reply(exchange, status, "text/plain", "");
        }
    }
}
