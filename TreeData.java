package com.rustinv;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Settings of the trees (saved with the world), the felled trees waiting to grow back and the converted chunks. */
public final class TreeData extends SavedData {
    private static final String NAME = "rustinv_trees";

    public record Pending(String dim, double x, double y, double z, int variant, int slot, long at) {
    }

    /** percent of the trees that exist (the others are hidden and cannot be touched) */
    public int density = 100;
    /** minutes until a felled tree grows back, 0 = never */
    public int respawnMinutes = 30;
    /** convert the old trees of every chunk the players come close to */
    public boolean auto = false;
    /** radius of the tree eraser item */
    public int eraseRadius = 32;
    public final List<Pending> pending = new ArrayList<>();
    /** overworld chunks that have been converted already (ChunkPos.asLong) */
    public final Set<Long> processed = new HashSet<>();

    public static TreeData get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(TreeData::load, TreeData::new, NAME);
    }

    private static TreeData load(CompoundTag t) {
        TreeData d = new TreeData();
        if (t.contains("Density")) {
            d.density = t.getInt("Density");
        }
        if (t.contains("Respawn")) {
            d.respawnMinutes = t.getInt("Respawn");
        }
        d.auto = t.getBoolean("Auto");
        if (t.contains("Radius")) {
            d.eraseRadius = t.getInt("Radius");
        }
        ListTag l = t.getList("Pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            d.pending.add(new Pending(c.getString("Dim"), c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"),
                    c.getInt("Variant"), c.getInt("Slot"), c.getLong("At")));
        }
        for (long v : t.getLongArray("Processed")) {
            d.processed.add(v);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putInt("Density", this.density);
        t.putInt("Respawn", this.respawnMinutes);
        t.putBoolean("Auto", this.auto);
        t.putInt("Radius", this.eraseRadius);
        ListTag l = new ListTag();
        for (Pending p : this.pending) {
            CompoundTag c = new CompoundTag();
            c.putString("Dim", p.dim());
            c.putDouble("X", p.x());
            c.putDouble("Y", p.y());
            c.putDouble("Z", p.z());
            c.putInt("Variant", p.variant());
            c.putInt("Slot", p.slot());
            c.putLong("At", p.at());
            l.add(c);
        }
        t.put("Pending", l);
        long[] pr = new long[this.processed.size()];
        int i = 0;
        for (long v : this.processed) {
            pr[i++] = v;
        }
        t.putLongArray("Processed", pr);
        return t;
    }
}
