package com.rustinv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every sleeping bag of the world (also in chunks that are not loaded): who owns it, where it lies, its name, and the
 * respawn cooldowns. The cooldown is shared by all bags of one chunk. Saved with the world.
 */
public final class BagRegistry extends SavedData {
    public static final int MAX = 5;
    public static final int COOLDOWN_TICKS = 250 * 20;
    private static final String NAME = "rustinv_bags";

    public static final class Bag {
        public final long id;
        public final UUID owner;
        public final String dim;
        public final double x;
        public final double y;
        public final double z;
        public String name;

        public Bag(long id, UUID owner, String dim, double x, double y, double z, String name) {
            this.id = id;
            this.owner = owner;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.name = name;
        }

        String chunkKey() {
            return this.dim + "|" + new ChunkPos(BlockPos.containing(this.x, this.y, this.z)).toLong();
        }
    }

    private final Map<Long, Bag> bags = new LinkedHashMap<>();
    /** chunk key -> game time (overworld) when the bags of that chunk work again */
    private final Map<String, Long> cooldowns = new HashMap<>();

    public static BagRegistry get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(BagRegistry::load, BagRegistry::new, NAME);
    }

    private static BagRegistry load(CompoundTag t) {
        BagRegistry r = new BagRegistry();
        ListTag l = t.getList("Bags", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            Bag b = new Bag(c.getLong("Id"), c.getUUID("Owner"), c.getString("Dim"), c.getDouble("X"),
                    c.getDouble("Y"), c.getDouble("Z"), c.getString("Name"));
            r.bags.put(b.id, b);
        }
        ListTag cd = t.getList("Cd", Tag.TAG_COMPOUND);
        for (int i = 0; i < cd.size(); i++) {
            CompoundTag c = cd.getCompound(i);
            r.cooldowns.put(c.getString("K"), c.getLong("T"));
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Bag b : this.bags.values()) {
            CompoundTag c = new CompoundTag();
            c.putLong("Id", b.id);
            c.putUUID("Owner", b.owner);
            c.putString("Dim", b.dim);
            c.putDouble("X", b.x);
            c.putDouble("Y", b.y);
            c.putDouble("Z", b.z);
            c.putString("Name", b.name);
            l.add(c);
        }
        t.put("Bags", l);
        ListTag cd = new ListTag();
        for (Map.Entry<String, Long> e : this.cooldowns.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("K", e.getKey());
            c.putLong("T", e.getValue());
            cd.add(c);
        }
        t.put("Cd", cd);
        return t;
    }

    public void add(Bag b) {
        this.bags.put(b.id, b);
        this.setDirty();
    }

    public void remove(long id) {
        if (this.bags.remove(id) != null) {
            this.setDirty();
        }
    }

    public Bag get(long id) {
        return this.bags.get(id);
    }

    public List<Bag> of(UUID owner) {
        List<Bag> out = new ArrayList<>();
        for (Bag b : this.bags.values()) {
            if (b.owner.equals(owner)) {
                out.add(b);
            }
        }
        return out;
    }

    public int count(UUID owner) {
        return this.of(owner).size();
    }

    public void rename(Bag b, String name) {
        b.name = name;
        this.setDirty();
    }

    /** ticks left until this bag (its chunk) can be used again */
    public int cooldownLeft(MinecraftServer s, Bag b) {
        Long t = this.cooldowns.get(b.chunkKey());
        if (t == null) {
            return 0;
        }
        return (int) Math.max(0L, t - s.overworld().getGameTime());
    }

    /** a respawn happened at this bag: every bag of its chunk waits */
    public void startCooldown(MinecraftServer s, Bag b) {
        long now = s.overworld().getGameTime();
        this.cooldowns.values().removeIf(t -> t <= now);
        this.cooldowns.put(b.chunkKey(), now + COOLDOWN_TICKS);
        this.setDirty();
    }
}
