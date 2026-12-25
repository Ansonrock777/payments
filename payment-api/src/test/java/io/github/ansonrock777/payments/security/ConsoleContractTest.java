package io.github.ansonrock777.payments.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

import io.github.ansonrock777.payments.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** What the console and the API have agreed on: the types, and who may call from a browser. */
@IntegrationTest
class ConsoleContractTest {

    /** The console's TypeScript types are made from this file. */
    static final Path SNAPSHOT = Path.of("..", "ops-console", "openapi.json");

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void theConsoleKnowsTheApiAsItIsNow() throws Exception {
        String live =
                mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        ObjectNode doc = (ObjectNode) json.readTree(live);
        doc.remove("servers"); // the address of this test, not a part of the API
        String now =
                json.writerWithDefaultPrettyPrinter().writeValueAsString(doc).replace("\r\n", "\n") + "\n";
        if (Boolean.getBoolean("openapi.write")) {
            Files.writeString(SNAPSHOT, now);
        }
        assertThat(Files.readString(SNAPSHOT).replace("\r\n", "\n"))
                .as("The API changed. Run this test with -Dopenapi.write=true, then: npm run gen:api")
                .isEqualTo(now);
    }

    @Test
    void onlyTheConsoleMayCallFromABrowserAndOnlyTheStaffPart() throws Exception {
        assertThat(preflight("http://localhost:3001", "/admin/payments").getHeader("Access-Control-Allow-Origin"))
                .isEqualTo("http://localhost:3001");
        assertThat(preflight("http://localhost:3001", "/jobs/1/retry").getStatus())
                .isEqualTo(200);
        assertThat(preflight("https://evil.example", "/admin/payments").getStatus())
                .isEqualTo(403);
        // An API key belongs on the shop's server, never in a web page.
        assertThat(preflight("http://localhost:3001", "/payments").getHeader("Access-Control-Allow-Origin"))
                .isNull();
    }

    private MockHttpServletResponse preflight(String origin, String path) throws Exception {
        return mvc.perform(options(path)
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andReturn()
                .getResponse();
    }
}
