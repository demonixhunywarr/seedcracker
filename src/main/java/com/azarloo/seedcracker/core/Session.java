package com.azarloo.seedcracker.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Everything collected about one world, identified by its hashed seed. */
public final class Session {
    private final List<Observation> observations = new ArrayList<>();
    private final Path file;
    private final Long hashedSeed;
    private Long worldSeed;

    private Session(Path file, Long hashedSeed) {
        this.file = file;
        this.hashedSeed = hashedSeed;
    }

    public static Session temporary() {
        return new Session(null, null);
    }

    public static Session load(Path directory, long hashedSeed) throws IOException {
        Session session = new Session(directory.resolve(String.format("%016x.txt", hashedSeed)), hashedSeed);
        if (!Files.exists(session.file)) return session;
        for (String line : Files.readAllLines(session.file, StandardCharsets.UTF_8)) {
            String[] parts = line.trim().split("\\s+");
            try {
                if (parts.length == 2 && parts[0].equals("seed")) {
                    session.worldSeed = Long.parseLong(parts[1]);
                } else if (parts.length == 3 && StructureType.byId(parts[0]) != null) {
                    session.observations.add(new Observation(StructureType.byId(parts[0]),
                            Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                }
            } catch (NumberFormatException ignored) {
                // Skip damaged lines.
            }
        }
        return session;
    }

    public void save() throws IOException {
        if (file == null) return;
        List<String> lines = new ArrayList<>();
        if (worldSeed != null) lines.add("seed " + worldSeed);
        for (Observation o : observations) lines.add(o.type().id + " " + o.chunkX() + " " + o.chunkZ());
        Files.createDirectories(file.getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    public enum AddResult { ADDED, DUPLICATE, IMPOSSIBLE, REGION_TAKEN }

    public AddResult add(Observation o) {
        if (!o.isPossible()) return AddResult.IMPOSSIBLE;
        if (observations.contains(o)) return AddResult.DUPLICATE;
        for (Observation other : observations) {
            // The game places at most one structure of a kind per region.
            if (other.type() == o.type() && other.regionX() == o.regionX() && other.regionZ() == o.regionZ()) {
                return AddResult.REGION_TAKEN;
            }
        }
        observations.add(o);
        // Keep an already cracked seed if the new structure agrees with it.
        if (worldSeed != null && !new Placement(o).matches(worldSeed & Placement.MASK)) worldSeed = null;
        return AddResult.ADDED;
    }

    public List<Observation> observations() {
        return List.copyOf(observations);
    }

    public boolean remove(int index) {
        if (index < 0 || index >= observations.size()) return false;
        observations.remove(index);
        worldSeed = null;
        return true;
    }

    public void clear() {
        observations.clear();
        worldSeed = null;
    }

    public double bits() {
        return observations.stream().mapToDouble(Observation::bits).sum();
    }

    public Long hashedSeed() {
        return hashedSeed;
    }

    public Long worldSeed() {
        return worldSeed;
    }

    public void setWorldSeed(long seed) {
        worldSeed = seed;
    }
}
