package io.github.ansonrock777.payments.job.algorithm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Always knows its smallest item. A binary tree that is kept in a list: the children of place i are at 2i+1 and
 * 2i+2, and no child is smaller than its parent. So the smallest is at place 0.
 *
 * <p>{@link #peek} is O(1). {@link #add} and {@link #poll} are O(log n): they walk one path of the tree. Not
 * thread-safe.
 */
public final class MinHeap<T> {

    private final List<T> items = new ArrayList<>();
    private final Comparator<? super T> order;

    public MinHeap(Comparator<? super T> order) {
        this.order = order;
    }

    /** Puts the item at the end and lets it rise while it is smaller than its parent. */
    public void add(T item) {
        items.add(item);
        int i = items.size() - 1;
        while (i > 0 && smaller(i, (i - 1) / 2)) {
            swap(i, (i - 1) / 2);
            i = (i - 1) / 2;
        }
    }

    /** @return the smallest item, or null */
    public T peek() {
        return items.isEmpty() ? null : items.getFirst();
    }

    /** Takes the smallest item out. The last one takes its place and sinks below every smaller child. */
    public T poll() {
        if (items.isEmpty()) {
            return null;
        }
        swap(0, items.size() - 1);
        T smallest = items.removeLast();
        int i = 0;
        while (2 * i + 1 < items.size()) {
            int child = 2 * i + 1;
            if (child + 1 < items.size() && smaller(child + 1, child)) {
                child++; // the smaller of the two, or it would end up above a smaller one
            }
            if (!smaller(child, i)) {
                break;
            }
            swap(i, child);
            i = child;
        }
        return smallest;
    }

    public int size() {
        return items.size();
    }

    public void clear() {
        items.clear();
    }

    private boolean smaller(int a, int b) {
        return order.compare(items.get(a), items.get(b)) < 0;
    }

    private void swap(int a, int b) {
        T old = items.get(a);
        items.set(a, items.get(b));
        items.set(b, old);
    }
}
