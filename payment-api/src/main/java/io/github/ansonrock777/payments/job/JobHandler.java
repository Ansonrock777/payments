package io.github.ansonrock777.payments.job;

import java.time.Duration;

/** Does one kind of work. It may run twice for the same job, so it must be safe to repeat. */
public interface JobHandler {

    JobType type();

    /** Called with no transaction open. An exception counts as {@link Retry}. */
    Outcome run(Job job);

    sealed interface Outcome {}

    record Done() implements Outcome {}

    /** Not needed any more, and nobody has to look at it. */
    record Cancelled(String reason) implements Outcome {}

    /** Try again later. {@code atLeast} is what the other side asked for (Retry-After), or null. */
    record Retry(String reason, Duration atLeast) implements Outcome {

        public Retry(String reason) {
            this(reason, null);
        }
    }

    /** Trying again cannot help. A person has to look. */
    record Dead(String reason) implements Outcome {}
}
