package com.rustinv;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The tools with a model with hands and animations in the first person (GeckoLib). */
public final class AnimatedTools {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS,
            RustInventoryMod.MODID);

    /** the salvaged axe: it replaces the netherite axe, with the same stats */
    public static final RegistryObject<Item> SALVAGED_AXE = ITEMS.register("salvaged_axe",
            () -> new SalvagedAxeItem(new Item.Properties().fireResistant()));

    private AnimatedTools() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(AnimatedTools::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(SALVAGED_AXE);
        }
    }
}
