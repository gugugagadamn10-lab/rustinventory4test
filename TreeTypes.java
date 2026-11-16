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

        /** trunk collision box relative to the tree position; odd rot = turned by 90 degrees */
        public AABB trunkBox(int rot) {
            double hx = (this.bx1 + 1 - this.bx0) / 2.0D + 0.05D;
            double hz = (this.bz1 + 1 - this.bz0) / 2.0D + 0.05D;
            if ((rot & 1) == 1) {
                double t = hx;
                hx = hz;
                hz = t;
            }
            return new AABB(-hx, 0.0D, -hz, hx, this.trunkH, hz);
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
