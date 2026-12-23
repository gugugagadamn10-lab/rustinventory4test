package com.rustinv;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * A WorldEdit schematic (.schem, Sponge format version 2) of a junk pile, read from the mod's data folder
 * (data/rustinventory/junk/musorka1.schem). Air is not kept: it must never carve the terrain. The WorldEdit "Offset" is
 * ignored: a pile is placed by the command around the position of the moderator, the footprint centre being the anchor.
 */
final class JunkSchem {
    private static final Logger LOG = LogManager.getLogger("RustInventory");
    private static final Map<String, JunkSchem> CACHE = new HashMap<>();

    final int w;
    final int h;
    final int l;
    /** indexed (y * l + z) * w + x, null = air */
    final BlockState[] blocks;
    /** rooted dirt blocks with free air above them (x, y, z): the places for the barrels */
    final List<int[]> spots = new ArrayList<>();

    static JunkSchem get(MinecraftServer server, int variant) {
        String name = "musorka" + variant;
        JunkSchem s = CACHE.get(name);
        if (s == null) {
            s = load(server, name);
            if (s != null) {
                CACHE.put(name, s);
            }
        }
        return s;
    }

    private static JunkSchem load(MinecraftServer server, String name) {
        ResourceLocation id = new ResourceLocation(RustInventoryMod.MODID, "junk/" + name + ".schem");
        try (InputStream in = server.getResourceManager().getResource(id).orElseThrow().open()) {
            return new JunkSchem(NbtIo.readCompressed(in));
        } catch (Exception ex) {
            LOG.error("Cannot read the junk pile schematic " + id, ex);
            return null;
        }
    }

    private JunkSchem(CompoundTag t) throws CommandSyntaxException {
        this.w = t.getShort("Width") & 0xFFFF;
        this.h = t.getShort("Height") & 0xFFFF;
        this.l = t.getShort("Length") & 0xFFFF;
        CompoundTag pal = t.getCompound("Palette");
        Map<Integer, BlockState> byId = new HashMap<>();
        for (String key : pal.getAllKeys()) {
            BlockState st = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), key, false)
                    .blockState();
            byId.put(pal.getInt(key), st);
        }
        byte[] data = t.getByteArray("BlockData");
        this.blocks = new BlockState[this.w * this.h * this.l];
        int idx = 0;
        int i = 0;
        while (i < data.length && idx < this.blocks.length) {
            int value = 0;
            int len = 0;
            while (true) {
                value |= (data[i] & 127) << (len++ * 7);
                if (len > 5) {
                    throw new IllegalStateException("VarInt is too big");
                }
                if ((data[i++] & 128) != 128) {
                    break;
                }
            }
            BlockState st = byId.get(value);
            this.blocks[idx++] = st == null || st.isAir() ? null : st;
        }
        for (int y = 0; y < this.h; y++) {
            for (int z = 0; z < this.l; z++) {
                for (int x = 0; x < this.w; x++) {
                    BlockState st = this.at(x, y, z);
                    if (st != null && st.is(Blocks.ROOTED_DIRT) && this.at(x, y + 1, z) == null) {
                        this.spots.add(new int[] {x, y, z});
                    }
                }
            }
        }
    }

    BlockState at(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= this.w || y >= this.h || z >= this.l) {
            return null;
        }
        return this.blocks[(y * this.l + z) * this.w + x];
    }

    /** world position of the schematic block (x, y, z) of a pile standing at the anchor, turned by rot quarter turns */
    BlockPos pos(BlockPos anchor, int rot, int x, int y, int z) {
        int dx = x - this.w / 2;
        int dz = z - this.l / 2;
        int rx;
        int rz;
        switch (rot & 3) {
            case 1:
                rx = -dz;
                rz = dx;
                break;
            case 2:
                rx = -dx;
                rz = -dz;
                break;
            case 3:
                rx = dz;
                rz = -dx;
                break;
            default:
                rx = dx;
                rz = dz;
                break;
        }
        return new BlockPos(anchor.getX() + rx, anchor.getY() + y, anchor.getZ() + rz);
    }

    static BlockState turn(BlockState st, int rot) {
        return st.rotate(Rotation.values()[rot & 3]);
    }

    /** the biggest distance from the anchor to the edge of the footprint, whatever the turn */
    int radius() {
        return Math.max(this.w, this.l) / 2 + 2;
    }
}
