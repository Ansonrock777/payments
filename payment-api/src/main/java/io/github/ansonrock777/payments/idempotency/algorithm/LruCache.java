package io.github.ansonrock777.payments.idempotency.algorithm;

import java.util.HashMap;
import java.util.Map;

/**
 * Keeps the {@code maxSize} entries that were used last. When it is full, the one that nobody has asked
 * for the longest time has to go (least recently used).
 *
 * <p>A hash map finds an entry in one step. A linked list remembers the order: newest at the front, oldest
 * at the back. Both {@link #get} and {@link #put} are O(1), because a node knows its two neighbours and can
 * be taken out without walking through the list.
 */
public final class LruCache<K, V> {

    private static final class Node<K, V> {
        final K key;
        V value;
        Node<K, V> newer;
        Node<K, V> older;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final int maxSize;
    private final Map<K, Node<K, V>> byKey = new HashMap<>();
    private Node<K, V> newest;
    private Node<K, V> oldest;

    public LruCache(int maxSize) {
        if (maxSize < 1) {
            throw new IllegalArgumentException("a cache needs room for at least 1 entry, was " + maxSize);
        }
        this.maxSize = maxSize;
    }

    /** @return the value, or null. Reading counts as using. */
    public synchronized V get(K key) {
        Node<K, V> node = byKey.get(key);
        if (node == null) {
            return null;
        }
        unlink(node);
        linkAsNewest(node);
        return node.value;
    }

    public synchronized void put(K key, V value) {
        Node<K, V> node = byKey.get(key);
        if (node != null) {
            node.value = value;
            unlink(node);
        } else {
            if (byKey.size() == maxSize) {
                byKey.remove(oldest.key);
                unlink(oldest);
            }
            node = new Node<>(key, value);
            byKey.put(key, node);
        }
        linkAsNewest(node);
    }

    public synchronized int size() {
        return byKey.size();
    }

    private void unlink(Node<K, V> node) {
        if (node.newer == null) {
            newest = node.older;
        } else {
            node.newer.older = node.older;
        }
        if (node.older == null) {
            oldest = node.newer;
        } else {
            node.older.newer = node.newer;
        }
        node.newer = null;
        node.older = null;
    }

    private void linkAsNewest(Node<K, V> node) {
        node.older = newest;
        if (newest == null) {
            oldest = node;
        } else {
            newest.newer = node;
        }
        newest = node;
    }
}
