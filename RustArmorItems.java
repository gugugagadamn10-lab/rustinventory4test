package com.rustinv;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class RustArmorItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RustInventoryMod.MODID);

    public static final RegistryObject<Item> METAL_MASK = ITEMS.register("metal_mask",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.HELMET, new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> METAL_CHESTPLATE = ITEMS.register("metal_chestplate",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> METAL_KILT = ITEMS.register("metal_kilt",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.LEGGINGS, new Item.Properties()));
    public static final RegistryObject<Item> METAL_BOOTS = ITEMS.register("metal_boots",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.BOOTS, new Item.Properties()));

    public static final RegistryObject<Item> COFFEE_HELMET = ITEMS.register("coffee_helmet",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.HELMET, new Item.Properties(), "rust_armor2"));
    public static final RegistryObject<Item> ROADSIGN_JACKET = ITEMS.register("roadsign_jacket",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.CHESTPLATE, new Item.Properties(), "rust_armor2"));
    public static final RegistryObject<Item> WORK_PANTS = ITEMS.register("work_pants",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.LEGGINGS, new Item.Properties(), "rust_armor2"));

    private RustArmorItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        org.apache.logging.log4j.LogManager.getLogger("RustInventory").info("Rust armor items registered: metal_mask, metal_chestplate, metal_kilt, metal_boots, coffee_helmet, roadsign_jacket, work_pants");
        bus.addListener(RustArmorItems::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) {
            e.accept(METAL_MASK);
            e.accept(METAL_CHESTPLATE);
            e.accept(METAL_KILT);
            e.accept(METAL_BOOTS);
            e.accept(COFFEE_HELMET);
            e.accept(ROADSIGN_JACKET);
            e.accept(WORK_PANTS);
        }
    }
}
