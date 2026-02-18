package com.learning;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;

public class StreamParallelSpeedupDemo {

    // ---- Tune these for your machine ----
    private static final int DATA_SIZE = 2_000_00; // 200k
    private static final int WARMUP_RUNS = 3;
    private static final int MEASURE_RUNS = 5;

    public static void main(String[] args) {
        System.out.println("Available processors: " + Runtime.getRuntime().availableProcessors());

        List<Integer> data = new Random(42)
                .ints(DATA_SIZE, 1, 10_000)
                .boxed()
                .collect(Collectors.toList());

        // A CPU-heavy function so parallel streams can show benefit.
        // (Pure function: no shared state => safe for parallel)
        IntUnaryOperator expensiveTransform = x -> expensiveCpuWork(x);

        // Warmup (JIT)
        for (int i = 0; i < WARMUP_RUNS; i++) {
            imperativePipeline(data, expensiveTransform);
            streamPipelineSequential(data, expensiveTransform);
            streamPipelineParallel(data, expensiveTransform);
        }

        // Measure multiple times and take best/avg (here: avg)
        long imperativeAvg = avgTimeNanos(() -> imperativePipeline(data, expensiveTransform), MEASURE_RUNS);
        long seqAvg        = avgTimeNanos(() -> streamPipelineSequential(data, expensiveTransform), MEASURE_RUNS);
        long parAvg        = avgTimeNanos(() -> streamPipelineParallel(data, expensiveTransform), MEASURE_RUNS);

        // Print results
        System.out.println("\n=== Speed Profile (avg of " + MEASURE_RUNS + " runs) ===");
        System.out.printf("%-25s %12s%n", "Variant", "Time");
        System.out.println("--------------------------------------------------");
        System.out.printf("%-25s %12s%n", "Imperative (for-loop)", fmtNanos(imperativeAvg));
        System.out.printf("%-25s %12s%n", "Stream (sequential)", fmtNanos(seqAvg));
        System.out.printf("%-25s %12s%n", "Stream (parallel)", fmtNanos(parAvg));

        System.out.println("\n=== Speedup (lower is better time) ===");
        System.out.printf("Seq vs Imperative:   %.2fx%n", (double) imperativeAvg / (double) seqAvg);
        System.out.printf("Parallel vs Seq:     %.2fx%n", (double) seqAvg / (double) parAvg);
        System.out.printf("Parallel vs Imperative: %.2fx%n", (double) imperativeAvg / (double) parAvg);

        // Sanity check: all should produce identical results
        long r1 = imperativePipeline(data, expensiveTransform);
        long r2 = streamPipelineSequential(data, expensiveTransform);
        long r3 = streamPipelineParallel(data, expensiveTransform);

        System.out.println("\nSanity check results equal? " + (r1 == r2 && r2 == r3));
        System.out.println("Result = " + r1);
    }

    /**
     * Imperative pipeline:
     * 1) transform (expensive)
     * 2) filter (keep even)
     * 3) map (multiply)
     * 4) reduce (sum)
     */
    static long imperativePipeline(List<Integer> data, IntUnaryOperator expensiveTransform) {
        long sum = 0;
        for (int x : data) {
            int t = expensiveTransform.applyAsInt(x);
            if ((t & 1) == 0) {              // even
                int mapped = t * 3;
                sum += mapped;
            }
        }
        return sum;
    }

    /**
     * Same pipeline using sequential stream.
     */
    static long streamPipelineSequential(List<Integer> data, IntUnaryOperator expensiveTransform) {
        return data.stream()
                .mapToInt(expensiveTransform::applyAsInt)
                .filter(t -> (t & 1) == 0)
                .map(t -> t * 3)
                .asLongStream()
                .sum();
    }

    /**
     * Same pipeline using parallel stream.
     */
    static long streamPipelineParallel(List<Integer> data, IntUnaryOperator expensiveTransform) {
        return data.parallelStream()
                .mapToInt(expensiveTransform::applyAsInt)
                .filter(t -> (t & 1) == 0)
                .map(t -> t * 3)
                .asLongStream()
                .sum();
    }

    /**
     * CPU-heavy deterministic function (no shared state).
     * This is intentionally "work-y" to show benefit of parallel processing.
     */
    static int expensiveCpuWork(int x) {
        long v = x;
        // Do some pseudo-work (bit mixing + modular arithmetic)
        for (int i = 0; i < 200; i++) {
            v ^= (v << 13);
            v ^= (v >>> 7);
            v ^= (v << 17);
            v = (v * 31 + i) % 1_000_000_007L;
        }
        return (int) (v & 0x7fffffff);
    }

    static long avgTimeNanos(Runnable task, int runs) {
        long total = 0;
        for (int i = 0; i < runs; i++) {
            long start = System.nanoTime();
            task.run();
            long end = System.nanoTime();
            total += (end - start);
        }
        return total / runs;
    }

    static String fmtNanos(long nanos) {
        long ms = TimeUnit.NANOSECONDS.toMillis(nanos);
        return ms + " ms";
    }
}
