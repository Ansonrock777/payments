package io.github.ansonrock777.fakebank;

import java.time.Clock;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** A pretend bank. It keeps everything in memory, so a restart forgets every charge. */
@SpringBootApplication
public class FakeBankApplication {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(FakeBankApplication.class, args);
    }
}
