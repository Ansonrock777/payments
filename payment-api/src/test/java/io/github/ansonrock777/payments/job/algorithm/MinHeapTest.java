package io.github.ansonrock777.payments.job.algorithm;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.payments.support.PropertyCheck;
import java.util.Comparator;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Test;

class MinHeapTest {

    /** Java's PriorityQueue does the same. We compare every single step with it. */
    @Test
    void behavesLikeAPriorityQueue() {
        PropertyCheck.forAll("heap", r -> r.ints(300, 0, 150).toArray(), steps -> {
            var ours = new MinHeap<Integer>(Comparator.naturalOrder());
            var trusted = new PriorityQueue<Integer>();
            for (int step : steps) {
                if (step < 100) { // two times in three: add, with many equal numbers
                    ours.add(step % 40);
                    trusted.add(step % 40);
                } else {
                    assertThat(ours.poll()).isEqualTo(trusted.poll());
                }
                assertThat(ours.peek()).isEqualTo(trusted.peek());
                assertThat(ours.size()).isEqualTo(trusted.size());
            }
            while (!trusted.isEmpty()) {
                assertThat(ours.poll()).isEqualTo(trusted.poll());
            }
            assertThat(ours.poll()).isNull();
        });
    }

    @Test
    void anEmptyHeapHasNothing() {
        var heap = new MinHeap<Integer>(Comparator.naturalOrder());
        assertThat(heap.peek()).isNull();
        assertThat(heap.poll()).isNull();
        heap.add(1);
        heap.clear();
        assertThat(heap.size()).isZero();
    }
}
