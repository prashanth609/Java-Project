package com.learning;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public class LruCacheThreadSafeDemo {

    static class LruCache<K, V> {
        private final int capacity;
        private final ReentrantLock lock = new ReentrantLock();

        private final LinkedHashMap<K, V> map = new LinkedHashMap<K, V>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > capacity;
            }
        };

        public LruCache(int capacity) {
            this.capacity = capacity;
        }

        public V get(K key) {
            lock.lock();
            try {
                return map.get(key);
            } finally {
                lock.unlock();
            }
        }

        public void put(K key, V value) {
            lock.lock();
            try {
                map.put(key, value);
            } finally {
                lock.unlock();
            }
        }

        public int size() {
            lock.lock();
            try {
                return map.size();
            } finally {
                lock.unlock();
            }
        }

        @Override
        public String toString() {
            lock.lock();
            try {
                return map.toString();
            } finally {
                lock.unlock();
            }
        }
    }

    public static void main(String[] args) {
        LruCache<Integer, String> cache = new LruCache<>(2);
        cache.put(1, "A");
        cache.put(2, "B");
        cache.get(1);
        cache.put(3, "C"); // evicts key=2
        System.out.println(cache); // {1=A, 3=C}
    }
}
