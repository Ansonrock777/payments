package io.github.ansonrock777.payments;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class HealthEndpointTest {

    @Autowired
    MockMvc mvc;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void endpointsThatWouldShowSecretsAreNotThere() throws Exception {
        for (String path : new String[] {"/actuator/env", "/actuator/beans", "/actuator/configprops"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            // Even staff get 404: the endpoints do not exist, they are not just locked.
            mvc.perform(get(path).with(httpBasic(STAFF, STAFF_PASSWORD))).andExpect(status().isNotFound());
        }
    }
}
