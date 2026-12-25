package io.github.ansonrock777.payments.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class SecretBoxTest {

    private final SecretBox box = new SecretBox(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void whatGoesInComesOut() {
        assertThat(box.open(box.lock("whsec_abc"))).isEqualTo("whsec_abc");
    }

    @Test
    void theSameSecretLooksDifferentEveryTime() {
        assertThat(box.lock("whsec_abc")).isNotEqualTo(box.lock("whsec_abc"));
    }

    @Test
    void aStoredValueThatWasChangedDoesNotOpen() {
        byte[] stored = box.lock("whsec_abc");
        stored[stored.length - 1] ^= 1;
        assertThatThrownBy(() -> box.open(stored)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aShortKeyIsRefusedAtStartUp() {
        assertThatThrownBy(() -> new SecretBox(Base64.getEncoder().encodeToString(new byte[16])))
                .hasMessageContaining("32 bytes");
    }
}
