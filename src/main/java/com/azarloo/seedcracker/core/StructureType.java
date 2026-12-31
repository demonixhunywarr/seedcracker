package com.azarloo.seedcracker.core;

/**
 * Overworld structures and their placement settings, taken from the vanilla 1.21.11
 * data pack (data/minecraft/worldgen/structure_set).
 */
public enum StructureType {
    // name, spacing, separation, salt, spread, can be added by standing in it
    DESERT_PYRAMID("desert_pyramid", 32, 8, 14357617, Spread.LINEAR, true),
    JUNGLE_TEMPLE("jungle_temple", 32, 8, 14357619, Spread.LINEAR, true),
    SWAMP_HUT("swamp_hut", 32, 8, 14357620, Spread.LINEAR, true),
    IGLOO("igloo", 32, 8, 14357618, Spread.LINEAR, true),
    OCEAN_MONUMENT("ocean_monument", 32, 5, 10387313, Spread.TRIANGULAR, true),
    BURIED_TREASURE("buried_treasure", 1, 0, 10387320, Spread.CHANCE, true),

    // Harder to read the start chunk from the world, so only "addchunk" accepts these.
    VILLAGE("village", 34, 8, 10387312, Spread.LINEAR, false),
    PILLAGER_OUTPOST("pillager_outpost", 32, 8, 165745296, Spread.LINEAR, false),
    SHIPWRECK("shipwreck", 24, 4, 165745295, Spread.LINEAR, false),
    OCEAN_RUIN("ocean_ruin", 20, 8, 14357621, Spread.LINEAR, false),
    RUINED_PORTAL("ruined_portal", 40, 15, 34222645, Spread.LINEAR, false),
    ANCIENT_CITY("ancient_city", 24, 8, 20083232, Spread.LINEAR, false),
    TRAIL_RUINS("trail_ruins", 34, 8, 83469867, Spread.LINEAR, false),
    TRIAL_CHAMBERS("trial_chambers", 34, 12, 94251327, Spread.LINEAR, false),
    WOODLAND_MANSION("woodland_mansion", 80, 20, 10387319, Spread.TRIANGULAR, false);

    public enum Spread { LINEAR, TRIANGULAR, CHANCE }

    public final String id;
    public final int spacing;
    public final int separation;
    public final int salt;
    public final Spread spread;
    public final boolean addableHere;

    StructureType(String id, int spacing, int separation, int salt, Spread spread, boolean addableHere) {
        this.id = id;
        this.spacing = spacing;
        this.separation = separation;
        this.salt = salt;
        this.spread = spread;
        this.addableHere = addableHere;
    }

    /** Number of possible chunk offsets per axis inside one region. */
    public int range() {
        return spacing - separation;
    }

    public static StructureType byId(String id) {
        for (StructureType type : values()) {
            if (type.id.equals(id)) return type;
        }
        return null;
    }
}
