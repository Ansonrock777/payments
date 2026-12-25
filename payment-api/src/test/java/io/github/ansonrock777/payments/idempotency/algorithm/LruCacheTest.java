package io.github.ansonrock777.payments.idempotency.algorithm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.support.PropertyCheck;
import io.github.ansonrock777.payments.support.Race;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LruCacheTest {

    @Test
    void theOneNobodyAskedForGoesFirst() {
        var cache = new LruCache<String, Integer>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a"); // now b is the oldest
        cache.put("c", 3);
        assertThat(cache.get("a")).isEqualTo(1);
        assertThat(cache.get("b")).isNull();
        assertThat(cache.get("c")).isEqualTo(3);
    }

    /** E38 */
    @Test
    void sizeOneWorksAndSizeZeroIsRefused() {
        var cache = new LruCache<String, Integer>(1);
        cache.put("a", 1);
        cache.put("a", 2);
        assertThat(cache.get("a")).isEqualTo(2);
        cache.put("b", 3);
        assertThat(cache.get("a")).isNull();
        assertThat(cache.get("b")).isEqualTo(3);
        assertThat(cache.size()).isEqualTo(1);
        assertThatThrownBy(() -> new LruCache<>(0)).isInstanceOf(IllegalArgumentException.class);
    }

    /** Java's LinkedHashMap can do the same. We compare every single step with it. */
    @Test
    void behavesLikeALinkedHashMapInAccessOrder() {
        record Case(int size, int[] steps) {}
        PropertyCheck.forAll(
                "lru", r -> new Case(r.nextInt(1, 6), r.ints(200, 0, 20).toArray()), c -> {
                    var ours = new LruCache<Integer, Integer>(c.size());
                    var trusted = new LinkedHashMap<Integer, Integer>(16, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<Integer, Integer> eldest) {
                            return size() > c.size();
                        }
                    };
                    for (int i = 0; i < c.steps().length; i++) {
                        int key = c.steps()[i] % 10;
                        if (c.steps()[i] < 10) {
                            ours.put(key, i);
                            trusted.put(key, i);
                        } else {
                            assertThat(ours.get(key)).isEqualTo(trusted.get(key));
                        }
                        assertThat(ours.size()).isEqualTo(trusted.size());
                    }
                });
    }

    @Test
    void manyThreadsDoNotBreakTheList() {
        var cache = new LruCache<Integer, Integer>(50);
        var outcomes = Race.run(8, t -> {
            for (int i = 0; i < 20_000; i++) {
                int key = (i * 31 + t) % 200;
                cache.put(key, key);
                Integer seen = cache.get((key + 7) % 200);
                if (seen != null && seen != (key + 7) % 200) {
                    throw new AssertionError("wrong value");
                }
            }
            return null;
        });
        assertThat(outcomes).allMatch(Race.Outcome::ok);
        assertThat(cache.size()).isEqualTo(50);
    }
}
