package com.azarloo.seedcracker.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Finds the seed in three steps:
 * <ol>
 *   <li>brute force the lowest ~20 bits using structures whose range is even,</li>
 *   <li>brute force the remaining bits of the 48-bit structure seed for each survivor,</li>
 *   <li>recover the top 16 bits from the hashed seed.</li>
 * </ol>
 */
public final class Cracker {
    /** Upper limit on step 2 so a crack cannot run for hours. */
    private static final long MAX_WORK = 1L << 35;
    private static final int MAX_CANDIDATES = 1 << 20;
    private static final double MIN_BITS_WITH_HASH = 36;
    private static final double MIN_BITS_WITHOUT_HASH = 46;

    public enum Status { FOUND, PARTIAL, NEED_MORE_DATA, NO_MATCH, CANCELLED }

    /**
     * @param worldSeed      set when status is FOUND
     * @param structureSeeds 48-bit candidates, set when status is PARTIAL
     * @param message        explanation for the player
     */
    public record Result(Status status, long worldSeed, List<Long> structureSeeds, String message) {
        private static Result of(Status status, String message) {
            return new Result(status, 0, List.of(), message);
        }
    }

    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicLong done = new AtomicLong();
    private volatile long total = 1;

    public void cancel() {
        cancelled.set(true);
    }

    /** Fraction of step 2 finished, from 0 to 1. */
    public double progress() {
        return Math.min(1.0, (double) done.get() / total);
    }

    /**
     * What a crack would look like with the data collected so far.
     *
     * @param moreNeeded         roughly how many more temples, huts or igloos are needed (0 = ready)
     * @param problem            why a crack cannot start yet, or null when ready
     * @param work               seeds step 2 has to try in the worst case
     * @param expectedCandidates structure seeds that will probably survive step 2
     */
    public record Plan(double bits, double bitsNeeded, int moreNeeded, String problem,
                       long work, double expectedCandidates, List<Long> lows, int lowBits) {
        public boolean ready() {
            return problem == null;
        }

        /** Worst-case run time for the given machine speed. */
        public double seconds(Speed speed, int threads) {
            return (work / speed.checksPerSecond()
                    + expectedCandidates * (1 << 16) / speed.hashesPerSecond()) / (threads * 0.7);
        }
    }

    /** Single-thread speed of this computer. */
    public record Speed(double checksPerSecond, double hashesPerSecond) {
    }

    /** Times a short burst of both inner loops. Takes well under a second. */
    public static Speed measureSpeed() {
        List<Placement> probe = inCheckOrder(List.of(
                new Observation(StructureType.DESERT_PYRAMID, 3, 5),
                new Observation(StructureType.JUNGLE_TEMPLE, 35, 5),
                new Observation(StructureType.SWAMP_HUT, 3, 37),
                new Observation(StructureType.IGLOO, 37, 40)));
        double checks = 0;
        double hashes = 0;
        long sink = 0;
        for (int round = 0; round < 3; round++) { // early rounds let the JIT warm up
            long start = System.nanoTime();
            sink += nextMatch(probe, 12345, 20, 0, 4_000_000);
            checks = 4_000_000 / Math.max(1e-9, (System.nanoTime() - start) / 1e9);
            start = System.nanoTime();
            sink += WorldSeeds.fromHash(sink, 0).isPresent() ? 1 : 0;
            hashes = (1 << 16) / Math.max(1e-9, (System.nanoTime() - start) / 1e9);
        }
        if (sink == Long.MIN_VALUE) throw new AssertionError(); // keeps the JIT from skipping the loops
        return new Speed(checks, hashes);
    }

    private static final double TEMPLE_BITS = 2 * Math.log(24) / Math.log(2);
    private static final int TEMPLE_LIFT_BITS = 6;
    private static final int MIN_LIFT_BITS = 13;

    /** Cheap enough (a few milliseconds) to call whenever the data changes. */
    public static Plan plan(List<Observation> observations, boolean hasHash) {
        double bits = observations.stream().mapToDouble(Observation::bits).sum();
        double needed = hasHash ? MIN_BITS_WITH_HASH : MIN_BITS_WITHOUT_HASH;
        List<Placement> liftable = observations.stream().map(Placement::new)
                .filter(p -> p.liftBits > 0).toList();
        int liftInfo = liftable.stream().mapToInt(p -> 2 * p.liftBits).sum();

        int more = 0;
        while (bits + more * TEMPLE_BITS < needed || liftInfo + more * TEMPLE_LIFT_BITS < MIN_LIFT_BITS) {
            more++;
        }
        if (more > 0) {
            return new Plan(bits, needed, more, "Find about " + more + " more temple, hut or igloo.",
                    0, 0, List.of(), 0);
        }

        // Step 1: the low bits.
        int lowBits = 17 + liftable.stream().mapToInt(p -> p.liftBits).max().orElseThrow();
        long highCount = 1L << (48 - lowBits);
        List<Long> lows = new ArrayList<>();
        lowSearch:
        for (long low = 0; low < (1L << lowBits); low++) {
            for (Placement p : liftable) {
                if (!p.matchesLow(low)) continue lowSearch;
            }
            lows.add(low);
            if (lows.size() > MAX_WORK / highCount) {
                return new Plan(bits, needed, 1, "These structures overlap too much. Find one more temple, hut or igloo.",
                        0, 0, List.of(), 0);
            }
        }
        if (lows.isEmpty()) {
            return new Plan(bits, needed, 0, noMatchMessage(), 0, 0, List.of(), lowBits);
        }
        // Structures are not independent of each other with this kind of generator, so
        // counting bits badly underestimates the leftovers. Sample the real search instead.
        double expected = sampleSurvivors(observations, lows, lowBits) * lows.size() * highCount;
        if (expected > MAX_CANDIDATES / 2.0) {
            return new Plan(bits, needed, 1, "Too many seeds would fit. Find one more temple, hut or igloo.",
                    0, 0, List.of(), 0);
        }
        return new Plan(bits, needed, 0, null, lows.size() * highCount,
                Math.max(1, expected), List.copyOf(lows), lowBits);
    }

    /** Fraction of step 2 seeds that pass every structure, from a fixed random sample. */
    private static double sampleSurvivors(List<Observation> observations, List<Long> lows, int lowBits) {
        List<Placement> all = inCheckOrder(observations);
        SplittableRandom random = new SplittableRandom(1);
        int samples = 1 << 21;
        int hits = 0;
        for (int i = 0; i < samples; i++) {
            long low = lows.get(i % lows.size());
            long seed = (random.nextLong(1L << (48 - lowBits)) << lowBits) | low;
            if (matchesAll(all, seed)) hits++;
        }
        return (double) hits / samples;
    }

    private static List<Placement> inCheckOrder(List<Observation> observations) {
        return observations.stream()
                .sorted(Comparator.comparingDouble(Observation::bits).reversed())
                .map(Placement::new)
                .toList();
    }

    public Result crack(List<Observation> observations, Long hashedSeed, int threads) throws InterruptedException {
        Plan plan = plan(observations, hashedSeed != null);
        if (!plan.ready()) {
            boolean noMatch = plan.moreNeeded() == 0;
            return Result.of(noMatch ? Status.NO_MATCH : Status.NEED_MORE_DATA, plan.problem());
        }

        List<Placement> all = inCheckOrder(observations);
        List<Long> lows = plan.lows();
        int lowBits = plan.lowBits();
        long highCount = 1L << (48 - lowBits);

        // Step 2 (and step 3 as soon as a candidate shows up)
        total = lows.size() * highCount;
        done.set(0);
        long block = 1L << 18;
        long blocksPerLow = (highCount + block - 1) / block;
        AtomicLong next = new AtomicLong();
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger candidateCount = new AtomicInteger();
        List<Long> candidates = new ArrayList<>();
        long[] worldSeed = new long[1];
        AtomicBoolean found = new AtomicBoolean();

        Runnable worker = () -> {
            long index;
            while (!stop.get() && !cancelled.get() && (index = next.getAndIncrement()) < blocksPerLow * lows.size()) {
                long low = lows.get((int) (index / blocksPerLow));
                long start = (index % blocksPerLow) * block;
                long end = Math.min(highCount, start + block);
                for (long high = start; high < end; high++) {
                    high = nextMatch(all, low, lowBits, high, end);
                    if (high == end) break;
                    long seed = (high << lowBits) | low;
                    if (candidateCount.incrementAndGet() > MAX_CANDIDATES) {
                        stop.set(true);
                        break;
                    }
                    synchronized (candidates) {
                        candidates.add(seed);
                    }
                    if (hashedSeed != null) {
                        OptionalLong full = WorldSeeds.fromHash(seed, hashedSeed);
                        if (full.isPresent() && found.compareAndSet(false, true)) {
                            worldSeed[0] = full.getAsLong();
                            stop.set(true);
                            break;
                        }
                    }
                }
                done.addAndGet(end - start);
            }
        };

        List<Thread> pool = new ArrayList<>();
        for (int i = 0; i < Math.max(1, threads); i++) {
            Thread thread = new Thread(worker, "azarloo-cracker-" + i);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.start();
            pool.add(thread);
        }
        for (Thread thread : pool) thread.join();

        if (cancelled.get()) return Result.of(Status.CANCELLED, "Stopped.");
        if (found.get()) return new Result(Status.FOUND, worldSeed[0], List.of(), "World seed found.");
        if (candidateCount.get() > MAX_CANDIDATES) {
            return Result.of(Status.NEED_MORE_DATA, "Too many seeds still fit. Find more structures.");
        }
        // With a hashed seed that nothing matched, a long list of candidates is no use to anyone.
        if (candidates.isEmpty() || (hashedSeed != null && candidates.size() > 3)) {
            return Result.of(Status.NO_MATCH, noMatchMessage());
        }
        return new Result(Status.PARTIAL, 0, List.copyOf(candidates), hashedSeed != null
                ? "Structure seed found, but it does not match the server's hashed seed. The server may use custom structure seeds or hide the real one."
                : "Structure seed found. No hashed seed, so the full world seed is not certain.");
    }

    /** First high part in [from, to) whose seed fits every structure, or {@code to}. */
    private static long nextMatch(List<Placement> placements, long low, int lowBits, long from, long to) {
        for (long high = from; high < to; high++) {
            if (matchesAll(placements, (high << lowBits) | low)) return high;
        }
        return to;
    }

    private static boolean matchesAll(List<Placement> placements, long seed) {
        for (int i = 0, size = placements.size(); i < size; i++) {
            if (!placements.get(i).matches(seed)) return false;
        }
        return true;
    }

    private static String noMatchMessage() {
        return "No seed fits all the data. One entry is probably wrong (check /azarloo list), "
                + "or the server hides its seed or uses custom structure seeds.";
    }
}
