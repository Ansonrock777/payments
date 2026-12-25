package io.github.ansonrock777.payments.job.algorithm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Puts things in an order in which everything comes after what it waits for (Kahn's algorithm). Take whatever
 * waits for nothing, cross it off everybody's list, and repeat. If something is left over at the end, it waits
 * in a circle. O(things + links).
 */
public final class TopologicalSort {

    private TopologicalSort() {}

    /**
     * @param waitsFor each thing, and what it waits for. Everything it names must be a key too
     * @throws IllegalArgumentException if some wait for each other in a circle; the message names them
     */
    public static <T> List<T> sort(Map<T, ? extends Collection<T>> waitsFor) {
        Map<T, Integer> stillWaitingFor = new LinkedHashMap<>();
        Map<T, List<T>> waitingForMe = new HashMap<>();
        waitsFor.forEach((thing, others) -> {
            stillWaitingFor.put(thing, others.size());
            for (T other : others) {
                if (!waitsFor.containsKey(other)) {
                    throw new IllegalArgumentException(thing + " waits for " + other + ", which is not there");
                }
                waitingForMe.computeIfAbsent(other, k -> new ArrayList<>()).add(thing);
            }
        });

        Queue<T> free = new ArrayDeque<>();
        stillWaitingFor.forEach((thing, count) -> {
            if (count == 0) {
                free.add(thing);
            }
        });
        List<T> sorted = new ArrayList<>();
        while (!free.isEmpty()) {
            T next = free.remove();
            sorted.add(next);
            for (T waiting : waitingForMe.getOrDefault(next, List.of())) {
                if (stillWaitingFor.merge(waiting, -1, Integer::sum) == 0) {
                    free.add(waiting);
                }
            }
        }
        if (sorted.size() < waitsFor.size()) {
            stillWaitingFor.values().removeIf(count -> count == 0);
            throw new IllegalArgumentException("these wait for each other in a circle: " + stillWaitingFor.keySet());
        }
        return sorted;
    }
}
