package com.rustinv;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Scatters cloth bushes on grass in the overworld the first time a chunk is loaded
 * (works for already generated map chunks too, each chunk is processed once).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClothSpawner {
    /** Placement attempts per chunk (~3 bushes per 50 blocks on grassland). */
    private static final int ATTEMPTS = 24;

    private ClothSpawner() {
    }

    public static class Done extends SavedData {
        final LongOpenHashSet set = new LongOpenHashSet();

        static Done load(CompoundTag t) {
            Done d = new Done();
            for (long l : t.getLongArray("c")) d.set.add(l);
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t) {
            t.putLongArray("c", set.toLongArray());
            return t;
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return;
        if (!(e.getChunk() instanceof LevelChunk lc)) return;
        Done d = sl.getDataStorage().computeIfAbsent(Done::load, Done::new, "rustinventory_cloth");
        long key = lc.getPos().toLong();
        if (!d.set.add(key)) return;
        d.setDirty();
        RandomSource r = RandomSource.create(key * 341873128712L + sl.getSeed());
        int bx = lc.getPos().getMinBlockX(), bz = lc.getPos().getMinBlockZ();
        boolean placed = false;
        for (int i = 0; i < ATTEMPTS; i++) {
            int x = r.nextInt(16), z = r.nextInt(16);
            int y = lc.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(bx + x, y, bz + z);
            if (y <= sl.getMinBuildHeight() + 1) continue;
            if (lc.getBlockState(pos).isAir() && lc.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
                lc.setBlockState(pos, BoatRegistry.CLOTH_BUSH.get().defaultBlockState(), false);
                placed = true;
            }
        }
        if (placed) lc.setUnsaved(true);
    }
}
