package com.learning;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GcLogDiagnosisDemo {

    // Synthetic example lines (mix of normal and long pause)
    private static final String[] GC_LOG = {
            "2026-02-18T10:15:11.120+0530: 12.345: [GC pause (G1 Evacuation Pause) (young), 0.0456789 secs]",
            "2026-02-18T10:15:13.200+0530: 14.425: [GC pause (G1 Evacuation Pause) (young), 0.0900000 secs]",
            "2026-02-18T10:15:20.500+0530: 21.725: [GC pause (G1 Evacuation Pause) (mixed), 1.2500000 secs]",
            "2026-02-18T10:15:35.900+0530: 37.125: [Full GC (Allocation Failure), 3.8000000 secs]",
            "2026-02-18T10:15:40.100+0530: 41.325: [GC pause (G1 Humongous Allocation), 0.6500000 secs]"
    };

    static class GcEvent {
        final String type;
        final double pauseSecs;
        final String raw;

        GcEvent(String type, double pauseSecs, String raw) {
            this.type = type;
            this.pauseSecs = pauseSecs;
            this.raw = raw;
        }
    }

    public static void main(String[] args) {
        List<GcEvent> events = parseEvents(GC_LOG);

        double total = 0.0;
        double max = 0.0;
        int fullGcCount = 0;

        for (GcEvent e : events) {
            total += e.pauseSecs;
            max = Math.max(max, e.pauseSecs);
            if (e.type.toLowerCase().contains("full gc")) fullGcCount++;
        }

        System.out.println("Total GC events: " + events.size());
        System.out.printf("Total pause time: %.3f sec%n", total);
        System.out.printf("Max pause time: %.3f sec%n", max);
        System.out.println("Full GC count: " + fullGcCount);
        System.out.println();

        double longPauseThresholdSecs = 0.5; // 500ms (tune as needed)
        System.out.println("Long pauses (> " + (longPauseThresholdSecs * 1000) + " ms):");
        boolean found = false;

        for (GcEvent e : events) {
            if (e.pauseSecs > longPauseThresholdSecs) {
                found = true;
                System.out.printf("- %.3f sec | %s%n", e.pauseSecs, e.type);
                System.out.println("  line: " + e.raw);
                System.out.println("  quick diagnosis hints: " + diagnose(e));
                System.out.println();
            }
        }

        if (!found) {
            System.out.println("(none)");
        }

        System.out.println("What I would do next in real life:");
        printNextSteps();
    }

    private static List<GcEvent> parseEvents(String[] lines) {
        // Capture: event type inside [...] and pause time like "0.0456789 secs"
        // We'll grab the "...., X secs]" number and keep the bracket content as type.
        Pattern p = Pattern.compile("\\[(.*?),\\s*([0-9.]+)\\s*secs\\]");

        List<GcEvent> out = new ArrayList<>();
        for (String line : lines) {
            Matcher m = p.matcher(line);
            if (m.find()) {
                String type = m.group(1).trim();
                double secs = Double.parseDouble(m.group(2));
                out.add(new GcEvent(type, secs, line));
            }
        }
        return out;
    }

    private static String diagnose(GcEvent e) {
        String t = e.type.toLowerCase();

        if (t.contains("full gc")) {
            return "Full GC is usually a red flag: possible heap pressure, allocation spikes, fragmentation, or metaspace issues. " +
                    "Check old gen occupancy trend, allocation rate, and why concurrent cycle didn’t keep up.";
        }

        if (t.contains("humongous")) {
            return "Humongous allocations in G1 can cause long pauses: large objects go directly to humongous regions. " +
                    "Look for big arrays/byte[]/buffers, large responses, or cache entries; consider reducing object size or tuning G1 regions.";
        }

        if (t.contains("mixed")) {
            return "Mixed GC pauses can become long if old regions to collect are many or evacuation is slow. " +
                    "Check if concurrent marking is finishing late, and whether promotion/evacuation failures are happening.";
        }

        if (t.contains("young")) {
            return "Long young pause usually indicates high allocation rate, too many objects to copy, or slow evacuation. " +
                    "Check allocation rate, GC threads, CPU saturation, and object survival rate.";
        }

        return "Check heap usage before/after, GC cause, and whether pauses correlate with allocation spikes or CPU pressure.";
    }

    private static void printNextSteps() {
        System.out.println("- Compare pause timestamps with app latency spikes (APM) and host CPU steal/saturation.");
        System.out.println("- If using JDK 17: enable unified logging: -Xlog:gc*,safepoint:file=gc.log:time,level,tags");
        System.out.println("- Look for patterns: frequent young GCs, rising old gen, concurrent cycle not keeping up.");
        System.out.println("- If Full GC appears: check heap sizing (-Xms/-Xmx), metaspace, and allocation behavior.");
        System.out.println("- Investigate large objects if Humongous Allocation shows up (heap dump / allocation profiling).");
        System.out.println("- Validate GC configuration (G1 defaults ok usually), but tune only after confirming root cause.");
    }
}
