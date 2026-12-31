package com.azarloo.seedcracker;

import com.azarloo.seedcracker.core.Observation;
import com.azarloo.seedcracker.core.StructureType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.HashSet;
import java.util.Set;

/**
 * Spots desert pyramids and buried treasure in loaded chunks. Both have a block at a
 * fixed position inside their first chunk, so only one column per chunk is checked.
 */
final class AutoFinder {
    private static final int RADIUS = 16;
    private static final int CHUNKS_PER_PASS = 100;

    private final Set<Long> scanned = new HashSet<>();
    private ClientLevel scannedLevel;
    private int ticks;

    void reset() {
        scanned.clear();
    }

    void tick(Minecraft client, Controller controller) {
        if (++ticks % 10 != 0) return;
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (level == null || player == null || level.dimension() != Level.OVERWORLD) return;
        if (level != scannedLevel) {
            scannedLevel = level;
            scanned.clear();
        }

        int centreX = player.blockPosition().getX() >> 4;
        int centreZ = player.blockPosition().getZ() >> 4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int budget = CHUNKS_PER_PASS;
        for (int x = centreX - RADIUS; x <= centreX + RADIUS && budget > 0; x++) {
            for (int z = centreZ - RADIUS; z <= centreZ + RADIUS && budget > 0; z++) {
                long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
                if (scanned.contains(key)) continue;
                // The bottom layer is bedrock, so air there means the chunk has not arrived yet.
                if (level.getBlockState(pos.set(x * 16, level.getMinY(), z * 16)).isAir()) continue;
                scanned.add(key);
                budget--;
                if (hasDesertPyramid(level, x, z)) {
                    controller.add(new Observation(StructureType.DESERT_PYRAMID, x, z), true);
                }
                if (hasBuriedTreasure(level, x, z)) {
                    controller.add(new Observation(StructureType.BURIED_TREASURE, x, z), true);
                }
            }
        }
    }

    /** The pressure plate above the TNT trap sits 10 blocks into the first chunk. */
    private static boolean hasDesertPyramid(ClientLevel level, int chunkX, int chunkZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY() + 2; y < 200; y++) {
            if (level.getBlockState(pos.set(chunkX * 16 + 10, y, chunkZ * 16 + 10)).is(Blocks.STONE_PRESSURE_PLATE)
                    && level.getBlockState(pos.set(chunkX * 16 + 10, y - 2, chunkZ * 16 + 10)).is(Blocks.TNT)) {
                return true;
            }
        }
        return false;
    }

    /** Buried treasure is always at block 9, 9 of its chunk, closed in by natural blocks. */
    private static boolean hasBuriedTreasure(ClientLevel level, int chunkX, int chunkZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY() + 1; y < 120; y++) {
            pos.set(chunkX * 16 + 9, y, chunkZ * 16 + 9);
            if (!level.getBlockState(pos).is(Blocks.CHEST)) continue;
            if (!isStone(level.getBlockState(pos.below()).getBlock())) continue;
            boolean buried = true;
            for (Direction direction : Direction.values()) {
                Block around = level.getBlockState(pos.relative(direction)).getBlock();
                buried &= isStone(around) || around == Blocks.SAND || around == Blocks.GRAVEL
                        || around == Blocks.DIRT || around == Blocks.CLAY || around == Blocks.COAL_ORE
                        || around == Blocks.IRON_ORE || around == Blocks.COPPER_ORE;
            }
            if (buried) return true;
        }
        return false;
    }

    private static boolean isStone(Block block) {
        return block == Blocks.SANDSTONE || block == Blocks.STONE || block == Blocks.ANDESITE
                || block == Blocks.GRANITE || block == Blocks.DIORITE;
    }
}
