package io.github.ansonrock777.payments.common;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * {@code t=1782400000,v1=<HMAC-SHA256 of "t.body">}. The time is signed too, so nobody can send an old
 * message again with a new time.
 */
public final class Signature {

    private Signature() {}

    /** One {@code v1} per secret: while a secret is being replaced, both the old and the new one sign. */
    public static String header(List<String> secrets, Instant now, byte[] body) {
        long t = now.getEpochSecond();
        return "t=" + t + secrets.stream().map(s -> ",v1=" + hmac(s, t, body)).collect(Collectors.joining());
    }

    static String hmac(String secret, long t, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((t + ".").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("every JDK has HmacSHA256", e);
        }
    }
}
