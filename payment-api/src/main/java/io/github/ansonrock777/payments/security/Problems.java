package io.github.ansonrock777.payments.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** RFC 9457 errors for the security filters, which run before ApiExceptionHandler can help. */
final class Problems {

    private Problems() {}

    /** Fixed text only, never request data, so building the JSON by hand is safe. */
    static void write(HttpServletResponse response, int status, String title, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter()
                .write("{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}"
                        .formatted(title, status, detail));
    }
}
