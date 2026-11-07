package com.rustinv;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import java.util.ArrayList;
import java.util.List;

/** Crafting components (icons in the inventory, a small sack model when dropped on the ground). */
public final class ComponentItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RustInventoryMod.MODID);
    private static final List<RegistryObject<Item>> ALL = new ArrayList<>();
    private static final String[] IDS = {"road_signs", "tarp", "rifle_body", "metal_spring", "metal_pipe", "metal_blade", "sheet_metal", "rope", "gears", "sewing_kit", "smg_body", "semi_auto_body"};

    static {
        for (String id : IDS) ALL.add(ITEMS.register(id, () -> new Item(new Item.Properties())));
    }

    private ComponentItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) ALL.forEach(e::accept);
        });
    }
}
