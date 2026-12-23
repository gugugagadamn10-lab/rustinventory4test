package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** The junk piles of the world (saved with it): where they stand, in what state they are, what was under them. */
public final class JunkData extends SavedData {
    private static final String NAME = "rustinv_junk";

    /** barrels are on the pile */
    public static final int ACTIVE = 0;
    /** all the barrels are broken, the pile disappears at {@link Pile#at} */
    public static final int EMPTY = 1;
    /** the pile is gone, it appears again at {@link Pile#at} */
    public static final int GONE = 2;

    public static final class Pile {
        public int id;
        public String dim = "minecraft:overworld";
        public BlockPos anchor = BlockPos.ZERO;
        public int variant = 1;
        public int rot;
        public int state = ACTIVE;
        /** game time of the next change of the state (EMPTY and GONE) */
        public long at;
        public int remaining;
        /** respawn it as soon as its chunks are loaded (the command /rustjunk respawn) */
        public boolean instant;
        /** what the pile replaced, to give it back when the pile disappears */
        public final List<BlockPos> origPos = new ArrayList<>();
        public final List<BlockState> origState = new ArrayList<>();
    }

    public final List<Pile> piles = new ArrayList<>();
    public int nextId = 1;

    public static JunkData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(JunkData::load, JunkData::new, NAME);
    }

    private static JunkData load(CompoundTag t) {
        JunkData d = new JunkData();
        d.nextId = Math.max(1, t.getInt("Next"));
        ListTag l = t.getList("Piles", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            Pile p = new Pile();
            p.id = c.getInt("Id");
            p.dim = c.getString("Dim");
            p.anchor = new BlockPos(c.getInt("X"), c.getInt("Y"), c.getInt("Z"));
            p.variant = c.getInt("Variant");
            p.rot = c.getInt("Rot");
            p.state = c.getInt("State");
            p.at = c.getLong("At");
            p.remaining = c.getInt("Remaining");
            p.instant = c.getBoolean("Instant");
            ListTag o = c.getList("Orig", Tag.TAG_COMPOUND);
            for (int k = 0; k < o.size(); k++) {
                CompoundTag e = o.getCompound(k);
                p.origPos.add(BlockPos.of(e.getLong("P")));
                p.origState.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), e.getCompound("S")));
            }
            d.piles.add(p);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putInt("Next", this.nextId);
        ListTag l = new ListTag();
        for (Pile p : this.piles) {
            CompoundTag c = new CompoundTag();
            c.putInt("Id", p.id);
            c.putString("Dim", p.dim);
            c.putInt("X", p.anchor.getX());
            c.putInt("Y", p.anchor.getY());
            c.putInt("Z", p.anchor.getZ());
            c.putInt("Variant", p.variant);
            c.putInt("Rot", p.rot);
            c.putInt("State", p.state);
            c.putLong("At", p.at);
            c.putInt("Remaining", p.remaining);
            c.putBoolean("Instant", p.instant);
            ListTag o = new ListTag();
            for (int k = 0; k < p.origPos.size(); k++) {
                CompoundTag e = new CompoundTag();
                e.putLong("P", p.origPos.get(k).asLong());
                e.put("S", NbtUtils.writeBlockState(p.origState.get(k)));
                o.add(e);
            }
            c.put("Orig", o);
            l.add(c);
        }
        t.put("Piles", l);
        return t;
    }
}
