package io.github.ansonrock777.payments.support;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.web.client.RestClient;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;

/** Project A, built from its own repo next to this one, with its own empty database. */
@TestConfiguration(proxyBeanMethods = false)
public class RealLedger {

    private static final String STAFF_PASSWORD = "test-ledger-password"; // same as in application.properties

    @Bean(destroyMethod = "stop")
    App realLedger() throws Exception {
        return new App();
    }

    @Bean
    DynamicPropertyRegistrar realLedgerAddress(App ledger) {
        return registry -> registry.add("payments.ledger.url", ledger::url);
    }

    public static class App {

        private final Network network = Network.newNetwork();
        private final PostgreSQLContainer db;
        private final GenericContainer<?> api;
        private final RestClient http;

        App() throws Exception {
            String path = System.getenv("LEDGER_PATH");
            Path repo = Path.of(path == null || path.isBlank() ? "../../ledger" : path)
                    .toAbsolutePath()
                    .normalize();
            if (!Files.exists(repo.resolve("ledger-api/Dockerfile"))) {
                throw new IllegalStateException("No ledger at " + repo + ". Clone it there or set LEDGER_PATH.");
            }
            db = new PostgreSQLContainer(PostgresTestDatabase.composeImage())
                    .withDatabaseName("ledger")
                    .withUsername("ledger_owner")
                    .withPassword("test-owner")
                    .withEnv("LEDGER_APP_PASSWORD", "test-app")
                    .withCopyFileToContainer(
                            MountableFile.forHostPath(repo.resolve("db/init/01-roles.sh"), 0755),
                            "/docker-entrypoint-initdb.d/01-roles.sh");
            db.withNetwork(network).withNetworkAliases("ledger-db").start();
            api = new GenericContainer<>(new ImageFromDockerfile("payments-e2e-ledger", false)
                            .withFileFromPath("Dockerfile", repo.resolve("ledger-api/Dockerfile"))
                            .withFileFromPath("pom.xml", repo.resolve("ledger-api/pom.xml"))
                            .withFileFromPath("src", repo.resolve("ledger-api/src")))
                    .withNetwork(network)
                    .withEnv("SPRING_DATASOURCE_URL", "jdbc:postgresql://ledger-db:5432/ledger")
                    .withEnv("SPRING_DATASOURCE_USERNAME", "ledger_app")
                    .withEnv("SPRING_DATASOURCE_PASSWORD", "test-app")
                    .withEnv("SPRING_FLYWAY_USER", "ledger_owner")
                    .withEnv("SPRING_FLYWAY_PASSWORD", "test-owner")
                    .withEnv("LEDGER_SEED_USER_PASSWORD", "test-user-password")
                    .withEnv("LEDGER_SEED_STAFF_PASSWORD", STAFF_PASSWORD)
                    .withExposedPorts(8080)
                    .waitingFor(Wait.forHttp("/actuator/health").withStartupTimeout(Duration.ofMinutes(3)));
            api.start();
            http = RestClient.builder()
                    .baseUrl(url())
                    .defaultHeaders(h -> h.setBasicAuth("staff", STAFF_PASSWORD))
                    .build();
        }

        public String url() {
            return "http://localhost:" + api.getMappedPort(8080);
        }

        /** Opens an account for one of the ledger's own demo users. */
        public long newAccount() throws Exception {
            String user = db.execInContainer(
                            "psql",
                            "-U",
                            "ledger_owner",
                            "-d",
                            "ledger",
                            "-tAc",
                            "SELECT id FROM users WHERE username = 'asha'")
                    .getStdout()
                    .strip();
            return http.post()
                    .uri("/accounts")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"ownerUserId\": " + user + "}")
                    .retrieve()
                    .body(JsonNode.class)
                    .get("id")
                    .asLong();
        }

        /** The amounts of all entries of this account, oldest first. */
        public List<Long> entries(long account) {
            return http.get()
                    .uri("/accounts/{id}/entries", account)
                    .retrieve()
                    .body(JsonNode.class)
                    .get("entries")
                    .valueStream()
                    .map(e -> e.get("amountPaise").asLong())
                    .toList();
        }

        /** Frozen: it accepts connections but never answers, which is worse than being off. */
        public void freeze() {
            DockerClientFactory.instance()
                    .client()
                    .pauseContainerCmd(api.getContainerId())
                    .exec();
        }

        public void unfreeze() {
            DockerClientFactory.instance()
                    .client()
                    .unpauseContainerCmd(api.getContainerId())
                    .exec();
        }

        void stop() {
            api.stop();
            db.stop();
            network.close();
        }
    }
}
