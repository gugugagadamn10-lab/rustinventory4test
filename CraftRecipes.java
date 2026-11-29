package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Rust crafting menu recipes (shared by client and server). */
public final class CraftRecipes {
    public static final int CRAFT_TICKS = 100; // 5 seconds each
    public static final int MAX_QUEUE = 30;

    public enum Cat {
        RESOURCES("resources"), WEAPONS("weapons"), AMMO("ammo"), MEDICAL("medical"), ARMOR("armor"), TOOLS("tools"),
        BUILD("build");

        public final String id;

        Cat(String id) {
            this.id = id;
        }
    }

    public record Ing(String item, int n) {
        public Item get() {
            return lookup(item);
        }
    }

    public record Recipe(String id, Cat cat, String out, int outN, List<Ing> ing) {
        public ItemStack stack() {
            return new ItemStack(lookup(out), outN);
        }

        public boolean valid() {
            if (lookup(out) == null) {
                return false;
            }
            for (Ing i : ing) {
                if (i.get() == null) {
                    return false;
                }
            }
            return true;
        }
    }

    public static final List<Recipe> ALL = new ArrayList<>();

    private static Ing i(String item, int n) {
        return new Ing(item, n);
    }

    private static void add(Cat cat, String out, int outN, Ing... ing) {
        ALL.add(new Recipe(out.replace(':', '_'), cat, out, outN, List.of(ing)));
    }

    static {
        String WOOD = "minecraft:coal";   // renamed "Дерево"
        String CLOTH = "minecraft:wheat"; // renamed "Ткань"
        String FUEL = "minecraft:magma_cream";
        String COBBLE = "minecraft:cobblestone";
        // resources
        add(Cat.RESOURCES, "minecraft:gunpowder", 1, i("jeg:brimstone_crystal", 1), i("minecraft:charcoal", 2));
        add(Cat.RESOURCES, FUEL, 4, i("minecraft:raw_gold", 2), i(CLOTH, 1));
        add(Cat.RESOURCES, "minecraft:charcoal", 1, i(WOOD, 1));
        // weapons
        add(Cat.WEAPONS, "jeg:primitive_bow", 1, i(CLOTH, 50), i(WOOD, 200));
        // ammo
        add(Cat.AMMO, "minecraft:arrow", 2, i(WOOD, 25), i(COBBLE, 10));
        // medical
        add(Cat.MEDICAL, "minecraft:rabbit_hide", 1, i(CLOTH, 4));
        // armor
        add(Cat.ARMOR, "rustinventory:wooden_legs", 1, i("rustinventory:rope", 1), i(WOOD, 200));
        add(Cat.ARMOR, "rustinventory:wooden_chest", 1, i("rustinventory:rope", 2), i(WOOD, 250));
        add(Cat.ARMOR, "rustinventory:wooden_helmet", 1, i(CLOTH, 15), i(WOOD, 200));
        // burlap clothes and hide gear (cloth only; adjust the numbers here)
        add(Cat.ARMOR, "rustinventory:burlap_headwrap", 1, i(CLOTH, 10));
        add(Cat.ARMOR, "rustinventory:burlap_shirt", 1, i(CLOTH, 20));
        add(Cat.ARMOR, "rustinventory:burlap_pants", 1, i(CLOTH, 20));
        add(Cat.ARMOR, "rustinventory:burlap_boots", 1, i(CLOTH, 10));
        add(Cat.ARMOR, "rustinventory:bandana", 1, i(CLOTH, 5));
        add(Cat.ARMOR, "rustinventory:hide_poncho", 1, i(CLOTH, 60));
        add(Cat.ARMOR, "rustinventory:wolf_hat", 1, i("minecraft:leather", 30), i(CLOTH, 15));
        add(Cat.ARMOR, "rustinventory:hide_gloves", 1, i("minecraft:leather", 10));
        add(Cat.ARMOR, "rustinventory:hand_wraps", 1, i(CLOTH, 15));
        add(Cat.ARMOR, "rustinventory:tshirt", 1, i(CLOTH, 30));
        add(Cat.ARMOR, "rustinventory:hide_pants", 1, i("minecraft:leather", 20));
        add(Cat.ARMOR, "rustinventory:rioter_helmet", 1, i(CLOTH, 15), i("minecraft:iron_ingot", 25));
        // tools
        add(Cat.TOOLS, "minecraft:wooden_pickaxe", 1, i(COBBLE, 10));
        add(Cat.TOOLS, "minecraft:stone_pickaxe", 1, i(COBBLE, 125), i(WOOD, 200));
        add(Cat.TOOLS, "minecraft:stone_axe", 1, i(COBBLE, 125), i(WOOD, 200));
        add(Cat.TOOLS, "rustinventory:building_plan", 1, i(WOOD, 25));
        add(Cat.TOOLS, "rustinventory:hammer", 1, i(WOOD, 100));
        // building
        add(Cat.BUILD, "minecraft:emerald_block", 1, i(WOOD, 1000));
        add(Cat.BUILD, "rustinventory:wooden_door", 1, i(WOOD, 200));
        add(Cat.BUILD, "rustinventory:metal_door", 1, i("minecraft:iron_ingot", 250));
        add(Cat.BUILD, "rustinventory:code_lock", 1, i("minecraft:iron_ingot", 100));
        add(Cat.BUILD, "rustinventory:chest", 1, i(WOOD, 250));
        add(Cat.BUILD, "rustinventory:ladder", 1, i(WOOD, 300));
        add(Cat.BUILD, "rustinventory:sleeping_bag", 1, i(CLOTH, 30));
        add(Cat.BUILD, "rustinventory:furnace", 1, i(FUEL, 50), i(COBBLE, 250), i(WOOD, 200));
        add(Cat.BUILD, "jeg:scrap_workbench", 1, i("jeg:scrap", 50), i("minecraft:iron_ingot", 125), i(WOOD, 500));
        add(Cat.BUILD, "minecraft:chest", 1, i(WOOD, 250), i("minecraft:iron_ingot", 50));
    }

    private CraftRecipes() {
    }

    /** null when the item does not exist (e.g. the other mod is not installed). */
    public static Item lookup(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        return ForgeRegistries.ITEMS.containsKey(rl) ? ForgeRegistries.ITEMS.getValue(rl) : null;
    }

    public static List<Recipe> valid(Cat cat) {
        List<Recipe> r = new ArrayList<>();
        for (Recipe x : ALL) {
            if ((cat == null || x.cat() == cat) && x.valid()) {
                r.add(x);
            }
        }
        return r;
    }

    public static Recipe byId(String id) {
        for (Recipe x : ALL) {
            if (x.id().equals(id) && x.valid()) {
                return x;
            }
        }
        return null;
    }

    public static int count(Player p, Item item) {
        int n = 0;
        for (ItemStack st : p.getInventory().items) {
            if (st.is(item)) {
                n += st.getCount();
            }
        }
        for (ItemStack st : p.getInventory().offhand) {
            if (st.is(item)) {
                n += st.getCount();
            }
        }
        return n;
    }

    public static boolean canCraft(Player p, Recipe r, int qty) {
        for (Ing i : r.ing()) {
            if (count(p, i.get()) < (long) i.n() * qty) {
                return false;
            }
        }
        return true;
    }

    public static int maxCraftable(Player p, Recipe r) {
        int m = Integer.MAX_VALUE;
        for (Ing i : r.ing()) {
            m = Math.min(m, count(p, i.get()) / i.n());
        }
        return m == Integer.MAX_VALUE ? 0 : m;
    }

    public static void take(Player p, Item item, int n) {
        for (List<ItemStack> list : List.of(p.getInventory().items, p.getInventory().offhand)) {
            for (ItemStack st : list) {
                if (n <= 0) {
                    return;
                }
                if (st.is(item)) {
                    int t = Math.min(n, st.getCount());
                    st.shrink(t);
                    n -= t;
                }
            }
        }
    }

    public static void give(Player p, Item item, int n) {
        while (n > 0) {
            int t = Math.min(n, item.getMaxStackSize(new ItemStack(item)));
            ItemStack s = new ItemStack(item, t);
            for (ItemStack ex : p.getInventory().items) {
                if (ex.is(item) && ex.hasTag()) {
                    s.setTag(ex.getTag().copy());
                    break;
                }
            }
            if (!p.getInventory().add(s)) {
                p.drop(s, false);
            }
            n -= t;
        }
    }
}
