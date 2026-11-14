package com.rustinv;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Cloth bushes appear over time instead of being scattered over every new chunk:
 * every INTERVAL_TICKS (120 s) each player in the overworld gets PER_PLAYER new bushes on grass,
 * 40..60 blocks away from them, and a chunk never holds more than MAX_PER_CHUNK bushes
 * (bushes that were already there count too).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClothSpawner {
    /** how often (ticks): 2400 = 120 s */
    private static final int INTERVAL_TICKS = 2400;
    /** new bushes per player per cycle */
    private static final int PER_PLAYER = 6;
    /** distance from the player (blocks) */
    private static final int MIN_DIST = 40;
    private static final int MAX_DIST = 60;
    /** at most this many bushes in one chunk */
    private static final int MAX_PER_CHUNK = 2;
    /** random spots tried for every bush before giving up */
    private static final int TRIES = 20;

    private ClothSpawner() {
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) {
            return;
        }
        if (sl.getGameTime() % INTERVAL_TICKS != 0L) {
            return;
        }
        for (ServerPlayer p : sl.players()) {
            if (!p.isSpectator()) {
                spawnAround(sl, p);
            }
        }
    }

    private static void spawnAround(ServerLevel sl, ServerPlayer p) {
        Block bush = BoatRegistry.CLOTH_BUSH.get();
        RandomSource r = sl.getRandom();
        int placed = 0;
        for (int n = 0; n < PER_PLAYER; n++) {
            for (int t = 0; t < TRIES; t++) {
                double a = r.nextDouble() * Math.PI * 2.0D;
                double d = MIN_DIST + r.nextDouble() * (MAX_DIST - MIN_DIST);
                int x = Mth.floor(p.getX() + Math.cos(a) * d);
                int z = Mth.floor(p.getZ() + Math.sin(a) * d);
                if (!sl.hasChunkAt(new BlockPos(x, 0, z))) {
                    continue; // not loaded: never force chunks to load
                }
                int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y <= sl.getMinBuildHeight() + 1) {
                    continue;
                }
                BlockPos pos = new BlockPos(x, y, z);
                if (!sl.getBlockState(pos).isAir() || !sl.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
                    continue;
                }
                if (count(sl, new ChunkPos(pos), bush) >= MAX_PER_CHUNK) {
                    continue;
                }
                sl.setBlock(pos, bush.defaultBlockState(), 3);
                placed++;
                break;
            }
        }
        org.apache.logging.log4j.LogManager.getLogger("RustInventory")
                .info("[cloth bushes] " + placed + " of " + PER_PLAYER + " placed near " + p.getGameProfile().getName());
    }

    /** bushes in a chunk: they stand on the surface, so only the 256 surface positions are looked at */
    private static int count(ServerLevel sl, ChunkPos cp, Block bush) {
        int n = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = cp.getMinBlockX() + dx;
                int z = cp.getMinBlockZ() + dz;
                m.set(x, sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (sl.getBlockState(m).is(bush)) {
                    n++;
                }
            }
        }
        return n;
    }
}
