package io.github.ansonrock777.payments;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PaymentApplication {

    public static void main(String[] args) {
        // Stored times are UTC, and the Postgres driver sends the JVM's zone at login. On Windows Java
        // calls India "Asia/Calcutta", a name the postgres:18 image does not know (found in Project A).
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(PaymentApplication.class, args);
    }
}
