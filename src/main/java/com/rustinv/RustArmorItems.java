package com.rustinv;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.apache.logging.log4j.LogManager;

public final class RustArmorItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, "rustinventory");

    // ---- HEAD segment ----
    public static final RegistryObject<Item> METAL_MASK = ITEMS.register("metal_mask",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.HELMET,
                    new Item.Properties().rarity(Rarity.RARE), "rust_armor", "rust_armor", null)
                    .blocking(WearSlot.FACE));                                                   // 14
    public static final RegistryObject<Item> COFFEE_HELMET = ITEMS.register("coffee_helmet",
            () -> new RustArmorItem(RustArmorMaterial.COFFEE, ArmorItem.Type.HELMET,
                    new Item.Properties(), "rust_armor2")
                    .blocking(WearSlot.FACE));                                                   // 12
    public static final RegistryObject<Item> WOODEN_HELMET = ITEMS.register("wooden_helmet",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.HELMET,
                    new Item.Properties(), "wooden_armor", "wooden_armor", WearSlot.HEAD));     // 9

    // ---- BODY segment ----
    public static final RegistryObject<Item> METAL_CHESTPLATE = ITEMS.register("metal_chestplate",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties()));                                                     // 15
    public static final RegistryObject<Item> ROADSIGN_JACKET = ITEMS.register("roadsign_jacket",
            () -> new RustArmorItem(RustArmorMaterial.ROADSIGN, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties(), "rust_armor2"));                                      // 13
    public static final RegistryObject<Item> WOODEN_CHEST = ITEMS.register("wooden_chest",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties(), "wooden_armor", "wooden_armor", WearSlot.CHEST));    // 6
    public static final RegistryObject<Item> HOODIE = ITEMS.register("hoodie",
            () -> new RustArmorItem(RustArmorMaterial.HOODIE, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties(), "hoodie", "hoodie", WearSlot.TORSO));                // 3
    public static final RegistryObject<Item> ROADSIGN_GLOVES = ITEMS.register("roadsign_gloves",
            () -> new RustArmorItem(RustArmorMaterial.ROADSIGN_GLOVES, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties(), "roadsign_gloves", "roadsign_clothes", WearSlot.HANDS)); // 3
    public static final RegistryObject<Item> WOODEN_GLOVES = ITEMS.register("wooden_gloves",
            () -> new RustArmorItem(RustArmorMaterial.WOOD_GLOVES, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties(), "wooden_gloves", "wooden_armor", WearSlot.HANDS));   // 2

    // ---- LEGS segment ----
    public static final RegistryObject<Item> METAL_KILT = ITEMS.register("metal_kilt",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.LEGGINGS,
                    new Item.Properties()));                                                     // 10
    public static final RegistryObject<Item> METAL_BOOTS = ITEMS.register("metal_boots",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.BOOTS,
                    new Item.Properties()));                                                     // 4
    public static final RegistryObject<Item> WORK_PANTS = ITEMS.register("work_pants",
            () -> new RustArmorItem(RustArmorMaterial.ROAD_PANTS, ArmorItem.Type.LEGGINGS,
                    new Item.Properties(), "rust_armor2"));                                      // 4
    public static final RegistryObject<Item> WOODEN_LEGS = ITEMS.register("wooden_legs",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.LEGGINGS,
                    new Item.Properties(), "wooden_armor", "wooden_armor", WearSlot.LEGS));     // 5

    private RustArmorItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        LogManager.getLogger("RustInventory").info(
                "Rust armor items registered: metal_mask, metal_chestplate, metal_kilt, metal_boots, coffee_helmet, "
                        + "roadsign_jacket, work_pants, wooden_helmet, wooden_chest, wooden_legs, wooden_gloves, "
                        + "hoodie, roadsign_gloves");
        bus.addListener(RustArmorItems::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(METAL_MASK);
            event.accept(METAL_CHESTPLATE);
            event.accept(METAL_KILT);
            event.accept(METAL_BOOTS);
            event.accept(COFFEE_HELMET);
            event.accept(ROADSIGN_JACKET);
            event.accept(WORK_PANTS);
            event.accept(WOODEN_HELMET);
            event.accept(WOODEN_CHEST);
            event.accept(WOODEN_LEGS);
            event.accept(WOODEN_GLOVES);
            event.accept(HOODIE);
            event.accept(ROADSIGN_GLOVES);
        }
    }
}
