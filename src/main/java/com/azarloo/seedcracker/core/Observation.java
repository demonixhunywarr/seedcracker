package com.azarloo.seedcracker.core;

/** One structure seen in the world: its type and the chunk it starts in. */
public record Observation(StructureType type, int chunkX, int chunkZ) {

    public int regionX() {
        return Math.floorDiv(chunkX, type.spacing);
    }

    public int regionZ() {
        return Math.floorDiv(chunkZ, type.spacing);
    }

    public int offsetX() {
        return Math.floorMod(chunkX, type.spacing);
    }

    public int offsetZ() {
        return Math.floorMod(chunkZ, type.spacing);
    }

    /** False if the game can never start this structure in this chunk, whatever the seed. */
    public boolean isPossible() {
        if (type.spread == StructureType.Spread.CHANCE) return true;
        return offsetX() < type.range() && offsetZ() < type.range();
    }

    /** Roughly how many bits of the seed this observation pins down. */
    public double bits() {
        return switch (type.spread) {
            case CHANCE -> -log2(0.01);
            case LINEAR -> 2 * log2(type.range());
            case TRIANGULAR -> triangularBits(offsetX()) + triangularBits(offsetZ());
        };
    }

    private double triangularBits(int offset) {
        int n = type.range();
        int ways = 0;
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                if ((a + b) / 2 == offset) ways++;
            }
        }
        return ways == 0 ? 0 : log2((double) n * n / ways);
    }

    private static double log2(double value) {
        return Math.log(value) / Math.log(2);
    }
}
