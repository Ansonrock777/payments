package io.github.ansonrock777.payments.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Locks webhook signing secrets before they go into the database (AES-GCM). GCM also notices if a
 * stored value was changed: opening it then fails instead of returning rubbish.
 */
@Component
public class SecretBox {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    SecretBox(@Value("${payments.secrets-key}") String base64Key) {
        byte[] bytes = Base64.getDecoder().decode(base64Key);
        if (bytes.length != 32) {
            throw new IllegalStateException("payments.secrets-key must be 32 bytes in base64");
        }
        this.key = new SecretKeySpec(bytes, "AES");
    }

    public byte[] lock(String secret) {
        // GCM is broken if one key ever uses the same IV twice, so every secret gets a new random one.
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        byte[] locked = run(Cipher.ENCRYPT_MODE, iv, secret.getBytes(StandardCharsets.UTF_8));
        return ByteBuffer.allocate(iv.length + locked.length)
                .put(iv)
                .put(locked)
                .array();
    }

    public String open(byte[] stored) {
        ByteBuffer in = ByteBuffer.wrap(stored);
        byte[] iv = new byte[IV_BYTES];
        in.get(iv);
        byte[] locked = new byte[in.remaining()];
        in.get(locked);
        return new String(run(Cipher.DECRYPT_MODE, iv, locked), StandardCharsets.UTF_8);
    }

    private byte[] run(int mode, byte[] iv, byte[] data) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not lock or open a stored secret", e);
        }
    }
}
