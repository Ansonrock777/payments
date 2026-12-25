package io.github.ansonrock777.fakebank;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** A pretend bank. It keeps everything in memory, so a restart forgets every charge. */
@SpringBootApplication
public class FakeBankApplication {

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(FakeBankApplication.class, args);
    }
}
