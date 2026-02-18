package com.learning;

import java.util.LinkedHashMap;
import java.util.Map;

public class LruCacheLinkedHashMapDemo {

    // NOT thread-safe by default.
    static class LruCache<K, V> extends LinkedHashMap<K, V> {
        private final int capacity;

        public LruCache(int capacity) {
            // accessOrder=true => reads move the entry to MRU position
            super(capacity, 0.75f, true);
            this.capacity = capacity;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return size() > capacity;
        }
    }

    public static void main(String[] args) {
        LruCache<Integer, String> cache = new LruCache<>(3);

        cache.put(1, "one");
        cache.put(2, "two");
        cache.put(3, "three");
        System.out.println("Initial: " + cache);

        cache.get(1);              // 1 becomes most recently used
        cache.put(4, "four");      // should evict LRU (which is 2)
        System.out.println("After get(1), put(4): " + cache);

        cache.get(3);              // 3 becomes MRU
        cache.put(5, "five");      // evict LRU (which is 1)
        System.out.println("After get(3), put(5): " + cache);
    }
}
