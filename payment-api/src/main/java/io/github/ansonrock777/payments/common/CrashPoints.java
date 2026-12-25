package io.github.ansonrock777.payments.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Lets a test cut the power at a chosen moment (idea from Project A). Does nothing unless the
 * {@code fault-test} profile is on AND {@code payments.crash.at} names the moment, for example
 * {@code after-bank:CAPTURE}. {@code halt} runs no clean-up, just like a real power cut.
 */
@Component
public class CrashPoints {

    public static final int EXIT_CODE = 99;

    private final String at;

    CrashPoints(Environment env, @Value("${payments.crash.at:}") String at) {
        this.at = env.matchesProfiles("fault-test") ? at : "";
    }

    public void reached(String moment, Enum<?> what) {
        if (!at.isEmpty() && at.equals(moment + ":" + what)) {
            Runtime.getRuntime().halt(EXIT_CODE);
        }
    }
}
