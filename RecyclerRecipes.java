package com.rustinv;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

/** Rust recycler yields. Result id "cloth" is the wheat named "Ткань". */
public final class RecyclerRecipes {
    public record Out(String id, int count) {
    }

    private static final String S = "jeg:scrap";
    private static final String F = "minecraft:iron_ingot";
    private static final String H = "jeg:gunmetal_ingot";

    public static final Map<String, List<Out>> MAP = Map.ofEntries(
            Map.entry("rustinventory:sheet_metal", List.of(new Out(S, 8), new Out(F, 100), new Out(H, 1))),
            Map.entry("rustinventory:road_signs", List.of(new Out(S, 5), new Out(H, 1))),
            Map.entry("rustinventory:metal_spring", List.of(new Out(S, 10), new Out(H, 1))),
            Map.entry("rustinventory:metal_pipe", List.of(new Out(S, 5), new Out(H, 1))),
            Map.entry("rustinventory:metal_blade", List.of(new Out(S, 2), new Out(F, 15))),
            Map.entry("rustinventory:gears", List.of(new Out(S, 10), new Out(F, 13))),
            Map.entry("rustinventory:rifle_body", List.of(new Out(S, 15), new Out(F, 75), new Out(H, 2))),
            Map.entry("rustinventory:smg_body", List.of(new Out(S, 15), new Out(H, 2))),
            Map.entry("rustinventory:semi_auto_body", List.of(new Out(S, 25), new Out(H, 2))),
            Map.entry("rustinventory:rope", List.of(new Out("cloth", 15))),
            Map.entry("rustinventory:sewing_kit", List.of(new Out("rustinventory:rope", 2), new Out("cloth", 10))),
            Map.entry("rustinventory:tarp", List.of(new Out("cloth", 50))),
            Map.entry("jeg:tech_trash", List.of(new Out(S, 20), new Out(H, 1))));

    private RecyclerRecipes() {
    }

    public static List<Out> of(ItemStack st) {
        if (st.isEmpty()) return null;
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(st.getItem());
        return k == null ? null : MAP.get(k.toString());
    }

    public static ItemStack make(Out o, int mult) {
        if (o.id().equals("cloth")) return ClothBushBlock.clothStack(o.count() * mult);
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(o.id()));
        return it == null || it == Items.AIR ? ItemStack.EMPTY : new ItemStack(it, o.count() * mult);
    }
}
