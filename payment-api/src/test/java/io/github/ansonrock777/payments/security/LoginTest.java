package io.github.ansonrock777.payments.security;

import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF;
import static io.github.ansonrock777.payments.support.PaymentFixtures.STAFF_PASSWORD;
import static io.github.ansonrock777.payments.support.PaymentFixtures.bearer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.payments.support.IntegrationTest;
import io.github.ansonrock777.payments.support.PaymentFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class LoginTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    PaymentFixtures fixtures;

    @Test
    void noKeyOrAWrongKeyIs401() throws Exception {
        mvc.perform(get("/payments/pay_x"))
                .andExpect(status().isUnauthorized())
                // This header would make a browser remember the staff login.
                .andExpect(header().doesNotExist("WWW-Authenticate"));
        for (String key : new String[] {"", "shop_wrong", fixtures.newShop().apiKey() + "x"}) {
            mvc.perform(get("/payments/pay_x").with(bearer(key)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }

    /** E41 */
    @Test
    void aShopCannotUseStaffEndpoints() throws Exception {
        var shop = fixtures.newShop();
        mvc.perform(post("/admin/merchants").with(shop.key())).andExpect(status().isForbidden());
        mvc.perform(get("/jobs/dead").with(shop.key())).andExpect(status().isForbidden());
    }

    @Test
    void staffCannotActAsAShop() throws Exception {
        mvc.perform(get("/payments/pay_x").with(httpBasic(STAFF, STAFF_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aWrongStaffPasswordIs401() throws Exception {
        mvc.perform(post("/admin/merchants").with(httpBasic(STAFF, "wrong"))).andExpect(status().isUnauthorized());
    }
}
