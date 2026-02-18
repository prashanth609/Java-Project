package com.learning;

import java.util.HashMap;
import java.util.Map;

public class LruCacheManualDemo {

    static class Node<K, V> {
        K key;
        V value;
        Node<K, V> prev, next;
        Node(K key, V value) { this.key = key; this.value = value; }
    }

    static class LruCache<K, V> {
        private final int capacity;
        private final Map<K, Node<K, V>> map = new HashMap<>();
        private Node<K, V> head; // MRU
        private Node<K, V> tail; // LRU

        public LruCache(int capacity) {
            this.capacity = capacity;
        }

        public V get(K key) {
            Node<K, V> node = map.get(key);
            if (node == null) return null;
            moveToFront(node);
            return node.value;
        }

        public void put(K key, V value) {
            Node<K, V> existing = map.get(key);
            if (existing != null) {
                existing.value = value;
                moveToFront(existing);
                return;
            }

            Node<K, V> node = new Node<>(key, value);
            map.put(key, node);
            addToFront(node);

            if (map.size() > capacity) {
                evictLeastRecentlyUsed();
            }
        }

        private void evictLeastRecentlyUsed() {
            if (tail == null) return;
            map.remove(tail.key);
            removeNode(tail);
        }

        private void moveToFront(Node<K, V> node) {
            removeNode(node);
            addToFront(node);
        }

        private void addToFront(Node<K, V> node) {
            node.prev = null;
            node.next = head;
            if (head != null) head.prev = node;
            head = node;
            if (tail == null) tail = node;
        }

        private void removeNode(Node<K, V> node) {
            Node<K, V> p = node.prev;
            Node<K, V> n = node.next;

            if (p != null) p.next = n;
            else head = n;

            if (n != null) n.prev = p;
            else tail = p;

            node.prev = node.next = null;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("[MRU -> LRU] ");
            Node<K, V> cur = head;
            while (cur != null) {
                sb.append(cur.key).append("=").append(cur.value);
                if (cur.next != null) sb.append(" -> ");
                cur = cur.next;
            }
            return sb.toString();
        }
    }

    public static void main(String[] args) {
        LruCache<Integer, String> cache = new LruCache<>(3);
        cache.put(1, "one");
        cache.put(2, "two");
        cache.put(3, "three");
        System.out.println(cache);

        cache.get(1);
        System.out.println("After get(1): " + cache);

        cache.put(4, "four"); // evicts 2
        System.out.println("After put(4): " + cache);
    }
}
