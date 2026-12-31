package com.azarloo.seedcracker.core;

/**
 * Re-implementation of how the game picks a structure's start chunk. It uses the
 * same 48-bit linear generator as java.util.Random, so only the lower 48 bits of
 * the world seed (the "structure seed") matter.
 */
final class Placement {
    static final long MULTIPLIER = 0x5DEECE66DL;
    static final long ADDEND = 0xBL;
    static final long MASK = (1L << 48) - 1;

    private final StructureType.Spread spread;
    private final long base;
    private final int range;
    final int offsetX;
    final int offsetZ;

    /** Number of seed bits that can be tested early from this structure (0 = none). */
    final int liftBits;

    Placement(Observation o) {
        StructureType type = o.type();
        this.spread = type.spread;
        this.base = o.regionX() * 341873128712L + o.regionZ() * 132897987541L + type.salt;
        this.range = type.range();
        this.offsetX = o.offsetX();
        this.offsetZ = o.offsetZ();
        boolean powerOfTwo = (range & -range) == range;
        this.liftBits = spread == StructureType.Spread.LINEAR && !powerOfTwo
                ? Integer.numberOfTrailingZeros(range) : 0;
    }

    static long step(long state) {
        return (state * MULTIPLIER + ADDEND) & MASK;
    }

    /** Cheap test that only looks at the low bits of the seed. Requires liftBits > 0. */
    boolean matchesLow(long lowSeed) {
        int mask = (1 << liftBits) - 1;
        long state = step(((lowSeed + base) ^ MULTIPLIER) & MASK);
        if (((int) (state >>> 17) & mask) != (offsetX & mask)) return false;
        state = step(state);
        return ((int) (state >>> 17) & mask) == (offsetZ & mask);
    }

    boolean matches(long structureSeed) {
        long state = ((structureSeed + base) ^ MULTIPLIER) & MASK;

        if (spread == StructureType.Spread.CHANCE) {
            state = step(state);
            return (int) (state >>> 24) / (float) (1 << 24) < 0.01f;
        }

        // java.util.Random#nextInt(bound), inlined so it can carry the state along.
        int draws = spread == StructureType.Spread.LINEAR ? 1 : 2;
        boolean powerOfTwo = (range & -range) == range;
        for (int axis = 0; axis < 2; axis++) {
            int sum = 0;
            for (int i = 0; i < draws; i++) {
                int value;
                if (powerOfTwo) {
                    state = step(state);
                    value = (int) ((range * (state >>> 17)) >> 31);
                } else {
                    int bits;
                    do {
                        state = step(state);
                        bits = (int) (state >>> 17);
                        // Temples all use 24; a constant divisor is far faster than a variable one.
                        value = range == 24 ? bits % 24 : bits % range;
                    } while (bits - value + (range - 1) < 0);
                }
                sum += value;
            }
            if (sum / draws != (axis == 0 ? offsetX : offsetZ)) return false;
        }
        return true;
    }
}
