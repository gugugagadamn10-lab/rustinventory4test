package com.rustinv;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;

/**
 * The tree models. They come from the schematics of the pack (converted to data/rustinventory/trees.json): every tree
 * is a list of blocks around a trunk. They are drawn by TreeRenderer; there are no blocks in the world.
 */
public final class TreeTypes {
    public static final class Type {
        public final String id;
        public final String species;
        public final BlockState[] palette;
        /** x, y, z, palette index (x / z relative to the corner of the schematic, y relative to the trunk base) */
        public final int[] blocks;
        public final float cx;
        public final float cz;
        public final int bx0;
        public final int bx1;
        public final int bz0;
        public final int bz1;
        public final int trunkH;
        public final int w;
        public final int h;
        public final int l;

        Type(String id, String species, BlockState[] palette, int[] blocks, float cx, float cz, int bx0, int bx1,
                int bz0, int bz1, int trunkH, int w, int h, int l) {
            this.id = id;
            this.species = species;
            this.palette = palette;
            this.blocks = blocks;
            this.cx = cx;
            this.cz = cz;
            this.bx0 = bx0;
            this.bx1 = bx1;
            this.bz0 = bz0;
            this.bz1 = bz1;
            this.trunkH = trunkH;
            this.w = w;
            this.h = h;
            this.l = l;
        }

        private int[] logCells;
        private final AABB[][] logBoxes = new AABB[4][];
        private final AABB[] bounds = new AABB[4];
        private final AABB[] core = new AABB[4];

        /** x, y, z triples of every log / wood block of the model */
        private synchronized int[] cells() {
            if (this.logCells == null) {
                List<Integer> l = new ArrayList<>();
                boolean[] log = new boolean[this.palette.length];
                for (int i = 0; i < log.length; i++) {
                    BlockState st = this.palette[i];
                    if (st != null) {
                        String p = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                        log[i] = p.endsWith("_log") || p.endsWith("_wood");
                    }
                }
                for (int i = 0; i + 3 < this.blocks.length; i += 4) {
                    int p = this.blocks[i + 3];
                    if (p >= 0 && p < log.length && log[p]) {
                        l.add(this.blocks[i]);
                        l.add(this.blocks[i + 1]);
                        l.add(this.blocks[i + 2]);
                    }
                }
                int[] r = new int[l.size()];
                for (int i = 0; i < r.length; i++) {
                    r[i] = l.get(i);
                }
                this.logCells = r;
            }
            return this.logCells;
        }

        private static AABB rotBox(double x0, double y0, double z0, double x1, double y1, double z1, int rot) {
            double ax;
            double az;
            double bx;
            double bz;
            switch (rot & 3) {
                case 1 -> {
                    ax = z0;
                    az = -x0;
                    bx = z1;
                    bz = -x1;
                }
                case 2 -> {
                    ax = -x0;
                    az = -z0;
                    bx = -x1;
                    bz = -z1;
                }
                case 3 -> {
                    ax = -z0;
                    az = x0;
                    bx = -z1;
                    bz = x1;
                }
                default -> {
                    ax = x0;
                    az = z0;
                    bx = x1;
                    bz = z1;
                }
            }
            return new AABB(Math.min(ax, bx), y0, Math.min(az, bz), Math.max(ax, bx), y1, Math.max(az, bz));
        }

        /** the exact boxes of all logs, relative to the tree position (rot applied) */
        public synchronized AABB[] logBoxes(int rot) {
            int r = rot & 3;
            if (this.logBoxes[r] == null) {
                int[] c = this.cells();
                AABB[] out = new AABB[c.length / 3];
                AABB all = null;
                for (int i = 0; i < out.length; i++) {
                    double x = c[i * 3] - this.cx;
                    double z = c[i * 3 + 2] - this.cz;
                    out[i] = rotBox(x, c[i * 3 + 1], z, x + 1.0D, c[i * 3 + 1] + 1.0D, z + 1.0D, r);
                    all = all == null ? out[i] : all.minmax(out[i]);
                }
                this.bounds[r] = all;
                this.logBoxes[r] = out;
            }
            return this.logBoxes[r];
        }

        /** the nearest point where the segment from-to (relative to the tree position) enters a log, or null */
        public Vec3 rayLogs(int rot, Vec3 from, Vec3 to) {
            AABB[] bx = this.logBoxes(rot);
            AABB all = this.bounds[rot & 3];
            if (all == null || !all.inflate(0.01D).clip(from, to).isPresent() && !all.contains(from)) {
                return null;
            }
            Vec3 best = null;
            double bd = Double.MAX_VALUE;
            for (AABB b : bx) {
                java.util.Optional<Vec3> h = b.clip(from, to);
                if (h.isPresent()) {
                    double d = h.get().distanceToSqr(from);
                    if (d < bd) {
                        bd = d;
                        best = h.get();
                    }
                }
            }
            return best;
        }

        /** the lateral extent of the logs, for the marker */
        public AABB logBounds(int rot) {
            this.logBoxes(rot);
            AABB b = this.bounds[rot & 3];
            return b == null ? this.trunkBox(rot) : b;
        }

        /** the narrow trunk box (collisions, fall-back): the logs of the upper half of the trunk */
        public synchronized AABB trunkBox(int rot) {
            int r = rot & 3;
            if (this.core[r] == null) {
                int[] c = this.cells();
                AABB all = null;
                for (int i = 0; i + 2 < c.length; i += 3) {
                    if (c[i + 1] >= this.trunkH / 2 && c[i + 1] < this.trunkH) {
                        double x = c[i] - this.cx;
                        double z = c[i + 2] - this.cz;
                        AABB b = rotBox(x, 0.0D, z, x + 1.0D, this.trunkH, z + 1.0D, r);
                        all = all == null ? b : all.minmax(b);
                    }
                }
                if (all == null) {
                    double hx = (this.bx1 + 1 - this.bx0) / 2.0D;
                    double hz = (this.bz1 + 1 - this.bz0) / 2.0D;
                    if ((r & 1) == 1) {
                        double t = hx;
                        hx = hz;
                        hz = t;
                    }
                    all = new AABB(-hx, 0.0D, -hz, hx, this.trunkH, hz);
                }
                this.core[r] = all.inflate(0.02D, 0.0D, 0.02D);
            }
            return this.core[r];
        }

        /** the largest radius of the trunk (marker distance) */
        public float trunkRadius() {
            return Math.max(this.bx1 + 1 - this.bx0, this.bz1 + 1 - this.bz0) / 2.0F + 0.06F;
        }

        public float hp() {
            return 100.0F * Math.max(0.8F, Math.min(2.0F, this.trunkH / 8.0F));
        }

        /** height range where the hit marker may appear */
        public float markMin() {
            return 0.6F;
        }

        public float markMax() {
            return Math.max(this.markMin() + 0.4F, Math.min(this.trunkH - 0.2F, 3.0F));
        }

        /** the size of the cube that surely contains the (falling) tree */
        public float reach() {
            return Math.max(this.h, Math.max(this.w, this.l)) + 2.0F;
        }
    }

    private static List<Type> types;

    private TreeTypes() {
    }

    public static synchronized List<Type> all() {
        if (types == null) {
            types = load();
        }
        return types;
    }

    public static Type get(int i) {
        List<Type> a = all();
        return i >= 0 && i < a.size() ? a.get(i) : null;
    }

    /** index by id (case insensitive), -1 if unknown */
    public static int indexOf(String id) {
        List<Type> a = all();
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).id.equalsIgnoreCase(id)) {
                return i;
            }
        }
        return -1;
    }

    /** a random tree of the species ("oak", "birch", "spruce", "palm"); -1 if there is none */
    public static int pick(String species, RandomSource rnd) {
        List<Type> a = all();
        List<Integer> ok = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).species.equalsIgnoreCase(species)) {
                ok.add(i);
            }
        }
        return ok.isEmpty() ? -1 : ok.get(rnd.nextInt(ok.size()));
    }

    private static List<Type> load() {
        List<Type> out = new ArrayList<>();
        try (InputStream in = TreeTypes.class.getResourceAsStream("/data/rustinventory/trees.json")) {
            if (in == null) {
                LogManager.getLogger().error("rustinventory: trees.json is missing");
                return out;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("trees")) {
                JsonObject o = el.getAsJsonObject();
                JsonArray pal = o.getAsJsonArray("palette");
                BlockState[] palette = new BlockState[pal.size()];
                for (int i = 0; i < palette.length; i++) {
                    try {
                        palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),
                                pal.get(i).getAsString(), false).blockState();
                    } catch (Exception ex) {
                        palette[i] = null;
                    }
                }
                JsonArray bl = o.getAsJsonArray("blocks");
                int[] blocks = new int[bl.size()];
                for (int i = 0; i < blocks.length; i++) {
                    blocks[i] = bl.get(i).getAsInt();
                }
                JsonArray size = o.getAsJsonArray("size");
                out.add(new Type(o.get("id").getAsString(), o.get("species").getAsString(), palette, blocks,
                        o.get("cx").getAsFloat(), o.get("cz").getAsFloat(), o.get("bx0").getAsInt(),
                        o.get("bx1").getAsInt(), o.get("bz0").getAsInt(), o.get("bz1").getAsInt(),
                        o.get("trunkH").getAsInt(), size.get(0).getAsInt(), size.get(1).getAsInt(),
                        size.get(2).getAsInt()));
            }
        } catch (Exception ex) {
            LogManager.getLogger().error("rustinventory: cannot read trees.json: " + ex);
        }
        return out;
    }
}
