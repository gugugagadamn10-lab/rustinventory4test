package com.rustinv;

import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * The furnace, 6 slots in a row like in Rust: fuel, 3 ore slots, the charcoal the fuel leaves behind, and one free slot.
 * Every ore slot that holds something smeltable works at the same time, so one ore in one slot is smelted alone,
 * three slots are smelted together. What is smelted goes into a stack of the same item, else into the free slot,
 * else into an ore slot that has become empty.
 * <p>
 * Fuel: minecraft:coal (called "Дерево" in this pack). One coal feeds one working slot for one second, an ore takes
 * 10 seconds, so one ore costs 10 coal. Every burnt coal leaves one charcoal in the charcoal slot.
 */
public final class FurnaceLogic {
    /** slot numbers of the furnace container (and of the menu) */
    public static final int FUEL = 0;
    public static final int ORE = 1;
    public static final int LANES = 3;
    public static final int CHARCOAL = 4;
    public static final int FREE = 5;
    public static final int SLOTS = 6;
    /** where smelted items may go, in this order */
    private static final int[] PLACES = {FREE, ORE, ORE + 1, ORE + 2};

    /** ticks one ore needs (10 s) */
    public static final int SMELT_TICKS = 200;
    /** slot-ticks one coal burns: 20 = one second of work of one slot, so one ore costs SMELT_TICKS / 20 = 10 coal */
    public static final int FUEL_TICKS = 20;
    /** charcoal left by one burnt coal */
    public static final int CHARCOAL_PER_FUEL = 1;

    /** ore -> what it smelts into */
    private static final Map<String, String> SMELTS = Map.of(
            "minecraft:raw_iron", "minecraft:iron_ingot",
            "jeg:raw_brimstone", "jeg:brimstone_crystal");

    private FurnaceLogic() {
    }

    /** the contents; the limit per slot is the stack size of the item (big stacks of the pack work) */
    public static SimpleContainer newContainer() {
        return new SimpleContainer(SLOTS) {
            @Override
            public int getMaxStackSize() {
                return 1000000;
            }
        };
    }

    public static boolean isFuel(ItemStack s) {
        return !s.isEmpty() && s.is(Items.COAL);
    }

    private static String key(ItemStack s) {
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(s.getItem());
        return k == null ? "" : k.toString();
    }

    /** what this ore smelts into (EMPTY: it does not) */
    public static ItemStack result(ItemStack ore) {
        if (ore.isEmpty()) {
            return ItemStack.EMPTY;
        }
        String r = SMELTS.get(key(ore));
        if (r == null) {
            return ItemStack.EMPTY;
        }
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(r));
        return it == null || it == Items.AIR ? ItemStack.EMPTY : new ItemStack(it);
    }

    public static boolean isOre(ItemStack s) {
        return !result(s).isEmpty();
    }

    /** is there room for one more of this result */
    private static boolean hasRoom(SimpleContainer c, ItemStack res) {
        for (int s : PLACES) {
            ItemStack o = c.getItem(s);
            if (o.isEmpty() || (ItemStack.isSameItemSameTags(o, res) && o.getCount() < o.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    /** can ore slot i work right now: it holds an ore and the result has a place (a last ore frees its own slot) */
    private static boolean canSmelt(SimpleContainer c, int i) {
        ItemStack ore = c.getItem(ORE + i);
        ItemStack res = result(ore);
        return !res.isEmpty() && (ore.getCount() == 1 || hasRoom(c, res));
    }

    private static void put(SimpleContainer c, ItemStack res) {
        for (int s : PLACES) {
            ItemStack o = c.getItem(s);
            if (!o.isEmpty() && ItemStack.isSameItemSameTags(o, res) && o.getCount() < o.getMaxStackSize()) {
                o.grow(1);
                c.setChanged();
                return;
            }
        }
        for (int s : PLACES) {
            if (c.getItem(s).isEmpty()) {
                c.setItem(s, res);
                return;
            }
        }
    }

    private static void addCharcoal(SimpleContainer c) {
        ItemStack ch = c.getItem(CHARCOAL);
        if (ch.isEmpty()) {
            c.setItem(CHARCOAL, new ItemStack(Items.CHARCOAL, CHARCOAL_PER_FUEL));
        } else if (ch.is(Items.CHARCOAL) && ch.getCount() + CHARCOAL_PER_FUEL <= ch.getMaxStackSize()) {
            ch.grow(CHARCOAL_PER_FUEL);
            c.setChanged();
        }
        // a full slot: the charcoal is lost, the furnace keeps working
    }

    private static void finish(SimpleContainer c, int i) {
        ItemStack res = result(c.getItem(ORE + i));
        if (res.isEmpty()) {
            return;
        }
        c.getItem(ORE + i).shrink(1);
        put(c, res);
        c.setChanged();
    }

    /** server side, every tick */
    static void tick(BuildPieceEntity e) {
        if (!e.furnaceOn()) {
            return;
        }
        SimpleContainer c = e.furnace();
        int[] prog = e.furnaceProgress();
        boolean[] work = new boolean[LANES];
        int n = 0;
        for (int i = 0; i < LANES; i++) {
            if (c.getItem(ORE + i).isEmpty()) {
                prog[i] = 0;
            }
            work[i] = canSmelt(c, i);
            if (work[i]) {
                n++;
            }
        }
        if (n == 0) {
            e.setFurnaceOn(false); // nothing to smelt: it goes out by itself
            return;
        }
        if (e.furnaceBurn() < n) {
            ItemStack f = c.getItem(FUEL);
            if (isFuel(f)) {
                f.shrink(1);
                c.setChanged();
                e.setFurnaceBurn(e.furnaceBurn() + FUEL_TICKS);
                addCharcoal(c);
            }
            if (e.furnaceBurn() < n) {
                e.setFurnaceOn(false); // out of fuel
                return;
            }
        }
        e.setFurnaceBurn(e.furnaceBurn() - n);
        for (int i = 0; i < LANES; i++) {
            if (!work[i]) {
                continue;
            }
            if (++prog[i] >= SMELT_TICKS) {
                prog[i] = 0;
                finish(c, i);
            }
        }
        if (e.level() instanceof ServerLevel sl) {
            long t = sl.getGameTime();
            // the mouth of the furnace is on the front side (local -z)
            double[] m = BuildPiece.rotate(0.0D, -0.55D, e.rot());
            double x = e.getX() + m[0];
            double z = e.getZ() + m[1];
            if (t % 6L == 0L) {
                sl.sendParticles(ParticleTypes.FLAME, x, e.getY() + 0.75D, z, 1, 0.08D, 0.05D, 0.08D, 0.005D);
            }
            if (t % 12L == 0L) {
                sl.sendParticles(ParticleTypes.SMOKE, e.getX(), e.getY() + 1.9D, e.getZ(), 1, 0.1D, 0.05D, 0.1D, 0.01D);
            }
            if (t % 70L == 0L) {
                sl.playSound(null, e.getX(), e.getY() + 0.8D, e.getZ(), SoundEvents.CAMPFIRE_CRACKLE,
                        SoundSource.BLOCKS, 0.6F, 1.0F);
            }
        }
    }
}
