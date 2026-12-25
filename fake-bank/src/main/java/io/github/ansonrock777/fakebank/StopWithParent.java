package io.github.ansonrock777.fakebank;

import java.io.IOException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Tests start the bank as a child process. If the test run is killed, its end of our input closes and we
 * stop too, so no forgotten bank keeps the jar locked.
 */
@Component
@ConditionalOnBooleanProperty("bank.stop-with-parent")
class StopWithParent {

    @EventListener(ApplicationReadyEvent.class)
    void watch() {
        Thread.ofPlatform().daemon().start(() -> {
            try {
                while (System.in.read() != -1) {
                    // ignore anything that is typed
                }
            } catch (IOException e) {
                // the same as closed
            }
            Runtime.getRuntime().halt(0);
        });
    }
}
