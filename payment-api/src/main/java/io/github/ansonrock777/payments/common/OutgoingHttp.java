package io.github.ansonrock777.payments.common;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;

/** Every call to the bank, the ledger or a shop is made with a client from here. */
@Component
public class OutgoingHttp {

    private final JdkClientHttpRequestFactory factory;

    OutgoingHttp(
            @Value("${payments.http.connect-timeout}") Duration connectTimeout,
            @Value("${payments.http.read-timeout}") Duration readTimeout) {
        // Redirects are never followed: a shop's address could point us at our own network (SSRF).
        this.factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
        factory.setReadTimeout(readTimeout);
    }

    /** A slow answer inside a transaction would hold row locks and a database connection. */
    public RestClient.Builder client() {
        return RestClient.builder().requestFactory(factory).requestInterceptor((request, body, next) -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new IllegalStateException("never call another server inside a database transaction");
            }
            return next.execute(request, body);
        });
    }
}
