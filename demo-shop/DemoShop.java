import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A pretend shop in one plain Java file. It calls the payment API and listens for its messages.
 *
 * <pre>
 *   java demo-shop/DemoShop.java listen                       needs SHOP_SECRET (whsec_...)
 *   java demo-shop/DemoShop.java pay 49900 tok_ok [key]       needs SHOP_API_KEY (shop_...)
 *   java demo-shop/DemoShop.java capture|refund|cancel|show pay_... [key]
 * </pre>
 */
public class DemoShop {

    static final String API = env("PAYMENTS_API", "http://localhost:8090");
    static final long MAX_AGE_SECONDS = 300;

    public static void main(String[] args) throws Exception {
        switch (args.length == 0 ? "help" : args[0]) {
            case "listen" -> listen(Integer.parseInt(env("SHOP_PORT", "8092")), env("SHOP_SECRET", null));
            case "pay" ->
                call("POST", "/payments", key(args, 3), """
                    {"amountPaise": %d, "customerToken": "%s", "reference": "order-%d"}""".formatted(
                                Long.parseLong(args[1]), args[2], Long.parseLong(args[1]) % 1000));
            case "capture", "refund", "cancel" ->
                call("POST", "/payments/" + args[1] + "/" + args[0], key(args, 2), null);
            case "show" -> call("GET", "/payments/" + args[1], null, null);
            default -> System.out.println("listen | pay <paise> <token> [key] | capture|refund|cancel|show <id> [key]");
        }
    }

    static void call(String method, String path, String key, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(API + path))
                .header("Authorization", "Bearer " + env("SHOP_API_KEY", null))
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(body));
        if (key != null) {
            request.header("Idempotency-Key", key);
            System.out.println("Idempotency-Key: " + key);
        }
        var reply = HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
        boolean replayed = reply.headers().firstValue("Idempotent-Replayed").isPresent();
        System.out.println(reply.statusCode() + (replayed ? " (replayed)" : "") + " " + reply.body());
    }

    static void listen(int port, String secret) throws Exception {
        Set<String> seen = new HashSet<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/hooks", exchange -> {
            byte[] body = exchange.getRequestBody().readNBytes(64 * 1024);
            String signature = exchange.getRequestHeaders().getFirst("Payments-Signature");
            int status = 400;
            // First the signature, on the exact bytes that arrived. Only then do we read them.
            if (isGenuine(signature, body, secret, Instant.now().getEpochSecond())) {
                status = 200;
                String text = new String(body, StandardCharsets.UTF_8);
                // The same event may come twice, for example when our "200" got lost. Do its work once.
                if (seen.add(field(text, "id"))) {
                    System.out.println("NEW " + field(text, "type") + " " + field(text, "paymentId"));
                } else {
                    System.out.println("AGAIN, ignored " + field(text, "id"));
                }
            } else {
                System.out.println("REFUSED a message with a bad signature");
            }
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        System.out.println("Shop is listening on " + server.getAddress().getPort());
    }

    static boolean isGenuine(String header, byte[] body, String secret, long now) {
        if (header == null) {
            return false;
        }
        Matcher time = Pattern.compile("(?:^|,)t=(\\d{1,12})(?:,|$)").matcher(header);
        if (!time.find()) {
            return false;
        }
        long t = Long.parseLong(time.group(1));
        if (Math.abs(now - t) > MAX_AGE_SECONDS) {
            return false; // an old message, recorded and sent again by somebody
        }
        byte[] expected = hmac(secret, t, body);
        // There are two signatures while the payment service is changing its secret. One match is enough.
        for (String part : header.split(",")) {
            if (part.matches("v1=[0-9a-f]{64}")
                    // equals() stops at the first wrong byte, and that time tells an attacker how close it was.
                    && MessageDigest.isEqual(expected, HexFormat.of().parseHex(part.substring(3)))) {
                return true;
            }
        }
        return false;
    }

    static byte[] hmac(String secret, long t, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((t + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(body);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Good enough for our own flat messages. A real shop would use a JSON library. */
    static String field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : "?";
    }

    static String key(String[] args, int index) {
        return args.length > index ? args[index] : UUID.randomUUID().toString();
    }

    static String env(String name, String fallback) {
        String value = System.getenv(name);
        if (value == null && fallback == null) {
            throw new IllegalStateException("Set " + name + " first.");
        }
        return value == null ? fallback : value;
    }
}
