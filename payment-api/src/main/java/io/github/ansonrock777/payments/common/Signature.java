package io.github.ansonrock777.payments.common;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * {@code t=1782400000,v1=<HMAC-SHA256 of "t.body">}. The time is signed too, so nobody can send an old
 * message again with a new time.
 */
public final class Signature {

    private static final Pattern FORM = Pattern.compile("t=(\\d{1,12})((?:,v1=[0-9a-f]{64}){1,4})");
    private static final Duration MAX_AGE = Duration.ofMinutes(5);

    private Signature() {}

    /** One {@code v1} per secret: while a secret is being replaced, both the old and the new one sign. */
    public static String header(List<String> secrets, Instant now, byte[] body) {
        long t = now.getEpochSecond();
        return "t=" + t + secrets.stream().map(s -> ",v1=" + hmac(s, t, body)).collect(Collectors.joining());
    }

    /** An old message is refused too: somebody could have recorded it and now sends it again. */
    public static boolean isGenuine(String header, List<String> secrets, Instant now, byte[] body) {
        Matcher m = header == null ? null : FORM.matcher(header);
        if (m == null || !m.matches()) {
            return false;
        }
        long t = Long.parseLong(m.group(1));
        if (Math.abs(now.getEpochSecond() - t) > MAX_AGE.toSeconds()) {
            return false;
        }
        for (String part : m.group(2).substring(1).split(",")) {
            for (String secret : secrets) {
                // Takes equally long wherever the first wrong character is. equals() would give hints.
                if (MessageDigest.isEqual(ascii(part.substring(3)), ascii(hmac(secret, t, body)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static String hmac(String secret, long t, byte[] body) {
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
