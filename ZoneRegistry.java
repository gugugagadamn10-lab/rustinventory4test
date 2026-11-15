package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/** Radiation zones and no-build zones of the world (made with the moderator wand + /rustzone). Saved with the world. */
public final class ZoneRegistry extends SavedData {
    private static final String NAME = "rustinv_zones";
    public static final String RADIATION = "radiation";
    public static final String NOBUILD = "nobuild";

    public static final class Zone {
        public final String name;
        public final String type;
        public final String dim;
        public final int x0, y0, z0, x1, y1, z1; // inclusive block corners (min / max)
        public final float intensity; // radiation per second

        public Zone(String name, String type, String dim, int x0, int y0, int z0, int x1, int y1, int z1,
                float intensity) {
            this.name = name;
            this.type = type;
            this.dim = dim;
            this.x0 = Math.min(x0, x1);
            this.y0 = Math.min(y0, y1);
            this.z0 = Math.min(z0, z1);
            this.x1 = Math.max(x0, x1);
            this.y1 = Math.max(y0, y1);
            this.z1 = Math.max(z0, z1);
            this.intensity = intensity;
        }

        public boolean contains(double x, double y, double z) {
            return x >= x0 && x < x1 + 1 && y >= y0 && y < y1 + 1 && z >= z0 && z < z1 + 1;
        }

        public boolean overlaps(AABB b) {
            return b.maxX > x0 && b.minX < x1 + 1 && b.maxY > y0 && b.minY < y1 + 1 && b.maxZ > z0
                    && b.minZ < z1 + 1;
        }
    }

    private final List<Zone> zones = new ArrayList<>();

    public static ZoneRegistry get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(ZoneRegistry::load, ZoneRegistry::new, NAME);
    }

    private static ZoneRegistry load(CompoundTag t) {
        ZoneRegistry r = new ZoneRegistry();
        ListTag l = t.getList("Zones", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            r.zones.add(new Zone(c.getString("Name"), c.getString("Type"), c.getString("Dim"), c.getInt("X0"),
                    c.getInt("Y0"), c.getInt("Z0"), c.getInt("X1"), c.getInt("Y1"), c.getInt("Z1"),
                    c.getFloat("Rad")));
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Zone z : zones) {
            CompoundTag c = new CompoundTag();
            c.putString("Name", z.name);
            c.putString("Type", z.type);
            c.putString("Dim", z.dim);
            c.putInt("X0", z.x0);
            c.putInt("Y0", z.y0);
            c.putInt("Z0", z.z0);
            c.putInt("X1", z.x1);
            c.putInt("Y1", z.y1);
            c.putInt("Z1", z.z1);
            c.putFloat("Rad", z.intensity);
            l.add(c);
        }
        t.put("Zones", l);
        return t;
    }

    public List<Zone> all() {
        return zones;
    }

    public void add(Zone z) {
        zones.removeIf(o -> o.name.equalsIgnoreCase(z.name));
        zones.add(z);
        setDirty();
    }

    public boolean remove(String name) {
        boolean r = zones.removeIf(o -> o.name.equalsIgnoreCase(name));
        if (r) {
            setDirty();
        }
        return r;
    }

    /** the strongest radiation zone at the point, or null */
    public Zone radiationAt(String dim, double x, double y, double z) {
        Zone best = null;
        for (Zone zn : zones) {
            if (zn.type.equals(RADIATION) && zn.dim.equals(dim) && zn.contains(x, y, z)
                    && (best == null || zn.intensity > best.intensity)) {
                best = zn;
            }
        }
        return best;
    }

    public boolean noBuildAt(String dim, BlockPos p) {
        for (Zone zn : zones) {
            if (zn.type.equals(NOBUILD) && zn.dim.equals(dim) && zn.contains(p.getX() + 0.5, p.getY() + 0.5,
                    p.getZ() + 0.5)) {
                return true;
            }
        }
        return false;
    }

    public boolean noBuildOverlaps(String dim, AABB b) {
        for (Zone zn : zones) {
            if (zn.type.equals(NOBUILD) && zn.dim.equals(dim) && zn.overlaps(b)) {
                return true;
            }
        }
        return false;
    }
}
