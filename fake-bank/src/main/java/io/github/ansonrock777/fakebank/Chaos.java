package io.github.ansonrock777.fakebank;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * For the long run: about four calls in ten go wrong. What goes wrong depends only on the seed, the bank key
 * and the number of the call, so the same seed breaks the same things, in whatever order they arrive.
 */
@Component
class Chaos {

    private static final Fault[] FAULTS = {
        Fault.TIMEOUT, Fault.DO_THEN_TIMEOUT, Fault.ERROR, Fault.DO_THEN_CUT, Fault.DO_THEN_CUT, Fault.REFUSE
    };

    private final Long seed;
    private final Map<String, Integer> calls = new ConcurrentHashMap<>();

    Chaos(@Value("${bank.chaos-seed:#{null}}") Long seed) {
        this.seed = seed;
    }

    /** The fault for this call, or null. */
    Fault fault(String bankKey) {
        if (seed == null) {
            return null;
        }
        RandomGenerator random = random(bankKey + "#" + calls.merge(bankKey, 1, Integer::sum));
        return random.nextInt(100) < 40 ? FAULTS[random.nextInt(FAULTS.length)] : null;
    }

    /** When to send the message about this result: normally once and at once; in chaos never, once or twice. */
    List<Duration> callbackDelays(String bankKey) {
        if (seed == null) {
            return List.of(Duration.ZERO);
        }
        RandomGenerator random = random(bankKey + "#callback");
        List<Duration> delays = new ArrayList<>();
        for (int i = random.nextInt(3); i > 0; i--) {
            delays.add(Duration.ofMillis(random.nextInt(1500)));
        }
        return delays;
    }

    private RandomGenerator random(String what) {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(seed * 31 + what.hashCode());
    }
}
