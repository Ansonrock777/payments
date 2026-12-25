package io.github.ansonrock777.payments.job.algorithm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ansonrock777.payments.support.PropertyCheck;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class TopologicalSortTest {

    @Test
    void whatIsWaitedForComesFirst() {
        assertThat(TopologicalSort.sort(
                        Map.of("reconcile", List.of("upload"), "upload", List.of("fetch"), "fetch", List.<String>of())))
                .containsExactly("fetch", "upload", "reconcile");
        assertThat(TopologicalSort.sort(Map.of())).isEmpty();
    }

    /** E37 */
    @Test
    void aCircleIsRefusedAndNamed() {
        assertThatThrownBy(() ->
                        TopologicalSort.sort(Map.of("a", List.of("b"), "b", List.of("a"), "c", List.<String>of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("a")
                .hasMessageContaining("b")
                .hasMessageNotContaining("c,");
        assertThatThrownBy(() -> TopologicalSort.sort(Map.of("a", List.of("a"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void waitingForSomethingUnknownIsRefused() {
        assertThatThrownBy(() -> TopologicalSort.sort(Map.of("a", List.of("nobody"))))
                .hasMessageContaining("nobody");
    }

    private static Map<Integer, Set<Integer>> randomGraph(RandomGenerator r) {
        int n = r.nextInt(1, 9);
        Map<Integer, Set<Integer>> graph = new HashMap<>();
        for (int i = 0; i < n; i++) {
            graph.put(i, new TreeSet<>());
        }
        for (int links = r.nextInt(0, 2 * n); links > 0; links--) {
            graph.get(r.nextInt(n)).add(r.nextInt(n));
        }
        return graph;
    }

    /** The slow, simple check for a circle: can anybody reach itself by following the links? */
    private static boolean hasCircle(Map<Integer, Set<Integer>> graph) {
        int n = graph.size();
        boolean[][] reach = new boolean[n][n];
        graph.forEach((a, others) -> others.forEach(b -> reach[a][b] = true));
        for (int via = 0; via < n; via++) {
            for (int a = 0; a < n; a++) {
                for (int b = 0; b < n; b++) {
                    reach[a][b] |= reach[a][via] && reach[via][b];
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (reach[i][i]) {
                return true;
            }
        }
        return false;
    }

    @Test
    void sortsEveryGraphWithoutACircleAndRefusesEveryOther() {
        PropertyCheck.forAll("topological sort", TopologicalSortTest::randomGraph, graph -> {
            if (hasCircle(graph)) {
                assertThatThrownBy(() -> TopologicalSort.sort(graph)).isInstanceOf(IllegalArgumentException.class);
                return;
            }
            List<Integer> sorted = TopologicalSort.sort(graph);
            assertThat(sorted).containsExactlyInAnyOrderElementsOf(graph.keySet());
            graph.forEach((a, others) ->
                    others.forEach(b -> assertThat(sorted.indexOf(b)).isLessThan(sorted.indexOf(a))));
        });
    }
}
