package com.azarloo.seedcracker.core;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** Turns a 48-bit structure seed back into the full 64-bit world seed. */
public final class WorldSeeds {
    private static final long INVERSE_MULTIPLIER = 0xDFE05BCB1365L;

    private WorldSeeds() {
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The "hashed seed" every server sends to clients when they join a world. */
    public static long hash(long worldSeed) {
        return hash(sha256(), new byte[8], worldSeed);
    }

    private static long hash(MessageDigest digest, byte[] buffer, long worldSeed) {
        for (int i = 0; i < 8; i++) buffer[i] = (byte) (worldSeed >>> (8 * i));
        byte[] out = digest.digest(buffer);
        long result = 0;
        for (int i = 7; i >= 0; i--) result = (result << 8) | (out[i] & 0xFF);
        return result;
    }

    /** Tries all 65,536 upper halves against the hashed seed. */
    public static OptionalLong fromHash(long structureSeed, long hashedSeed) {
        MessageDigest digest = sha256();
        byte[] buffer = new byte[8];
        for (long upper = 0; upper < (1 << 16); upper++) {
            long candidate = (upper << 48) | structureSeed;
            if (hash(digest, buffer, candidate) == hashedSeed) return OptionalLong.of(candidate);
        }
        return OptionalLong.empty();
    }

    /**
     * World seeds that java.util.Random#nextLong could have produced (which is how a
     * seed is chosen when the seed box is left empty) with these lower 48 bits.
     */
    public static List<Long> randomSeedsFor(long structureSeed) {
        List<Long> result = new ArrayList<>();
        long second = structureSeed & 0xFFFFFFFFL;
        long firstLow16 = ((structureSeed >>> 32) + ((int) second < 0 ? 1 : 0)) & 0xFFFF;
        for (long low = 0; low < (1 << 16); low++) {
            long state2 = (second << 16) | low;
            long state1 = ((state2 - Placement.ADDEND) * INVERSE_MULTIPLIER) & Placement.MASK;
            if (((state1 >>> 16) & 0xFFFF) != firstLow16) continue;
            long seed = ((long) (int) (state1 >>> 16) << 32) + (int) second;
            result.add(seed);
        }
        return result;
    }
}
