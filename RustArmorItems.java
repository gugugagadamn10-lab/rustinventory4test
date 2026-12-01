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
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.HELMET, new Item.Properties().rarity(Rarity.RARE),
                    "rust_armor", "rust_armor", null).armor(14).blocking(WearSlot.FACE));
    public static final RegistryObject<Item> METAL_CHESTPLATE = ITEMS.register("metal_chestplate",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.CHESTPLATE, new Item.Properties()).armor(15));
    public static final RegistryObject<Item> METAL_KILT = ITEMS.register("metal_kilt",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.LEGGINGS, new Item.Properties()).armor(10));
    public static final RegistryObject<Item> METAL_BOOTS = ITEMS.register("metal_boots",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.BOOTS, new Item.Properties()).armor(4));

    public static final RegistryObject<Item> COFFEE_HELMET = ITEMS.register("coffee_helmet",
            () -> new RustArmorItem(RustArmorMaterial.COFFEE, ArmorItem.Type.HELMET, new Item.Properties(), "rust_armor2").armor(12).blocking(WearSlot.FACE));
    public static final RegistryObject<Item> ROADSIGN_JACKET = ITEMS.register("roadsign_jacket",
            () -> new RustArmorItem(RustArmorMaterial.HQM, ArmorItem.Type.CHESTPLATE, new Item.Properties(), "rust_armor2").armor(13));
    public static final RegistryObject<Item> WORK_PANTS = ITEMS.register("work_pants",
            () -> new RustArmorItem(RustArmorMaterial.ROAD_PANTS, ArmorItem.Type.LEGGINGS, new Item.Properties(), "rust_armor2").armor(4));

    public static final RegistryObject<Item> WOODEN_HELMET = ITEMS.register("wooden_helmet",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.HELMET, new Item.Properties(),
                    "wooden_helmet", "wooden_armor", WearSlot.HEAD).armor(9));
    public static final RegistryObject<Item> WOODEN_CHEST = ITEMS.register("wooden_chest",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "wooden_chest", "wooden_armor", WearSlot.CHEST).armor(6));
    public static final RegistryObject<Item> WOODEN_LEGS = ITEMS.register("wooden_legs",
            () -> new RustArmorItem(RustArmorMaterial.WOOD, ArmorItem.Type.LEGGINGS, new Item.Properties(),
                    "wooden_legs", "wooden_armor", WearSlot.LEGS).armor(5));
    public static final RegistryObject<Item> WOODEN_GLOVES = ITEMS.register("wooden_gloves",
            () -> new RustArmorItem(RustArmorMaterial.WOOD_GLOVES, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "wooden_gloves", "wooden_armor", WearSlot.HANDS).armor(2));

    public static final RegistryObject<Item> WOLF_HAT = ITEMS.register("wolf_hat",
            () -> new RustArmorItem(RustArmorMaterial.WOLF, ArmorItem.Type.HELMET, new Item.Properties(),
                    "wolf_hat", "wolf", WearSlot.HEAD).armor(10));
    /** Face slot: can be worn under a wooden helmet (those don't block the face slot). */
    public static final RegistryObject<Item> BANDANA = ITEMS.register("bandana",
            () -> new RustArmorItem(RustArmorMaterial.BANDANA, ArmorItem.Type.HELMET, new Item.Properties(),
                    "bandana", "bandana", WearSlot.FACE).armor(2));

    public static final RegistryObject<Item> HOODIE = ITEMS.register("hoodie",
            () -> new RustArmorItem(RustArmorMaterial.HOODIE, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "hoodie", "hoodie", WearSlot.TORSO).armor(3));
    public static final RegistryObject<Item> ROADSIGN_GLOVES = ITEMS.register("roadsign_gloves",
            () -> new RustArmorItem(RustArmorMaterial.ROADSIGN_GLOVES, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "roadsign_gloves", "roadsign_clothes", WearSlot.HANDS).armor(3));

    /** Burlap clothes and hide gear. The headwrap blocks the face slot (nothing can be worn under it). */
    public static final RegistryObject<Item> BURLAP_HEADWRAP = ITEMS.register("burlap_headwrap",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.HELMET, new Item.Properties(),
                    "burlap_headwrap", "cloth_hide", WearSlot.HEAD).armor(5).blocking(WearSlot.FACE));
    /** pants slot: a kilt or wooden leggings can go over it */
    public static final RegistryObject<Item> BURLAP_PANTS = ITEMS.register("burlap_pants",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.LEGGINGS, new Item.Properties(),
                    "burlap_pants", "cloth_hide", WearSlot.PANTS).armor(5));
    public static final RegistryObject<Item> BURLAP_SHIRT = ITEMS.register("burlap_shirt",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "burlap_shirt", "cloth_hide", WearSlot.TORSO).armor(3));
    /** feet slot: can be worn under pants */
    public static final RegistryObject<Item> BURLAP_BOOTS = ITEMS.register("burlap_boots",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.BOOTS, new Item.Properties(),
                    "burlap_boots", "cloth_hide", WearSlot.FEET).armor(2));
    public static final RegistryObject<Item> HIDE_PONCHO = ITEMS.register("hide_poncho",
            () -> new RustArmorItem(RustArmorMaterial.HIDE, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "hide_poncho", "cloth_hide", WearSlot.CHEST).armor(4));
    public static final RegistryObject<Item> HIDE_GLOVES = ITEMS.register("hide_gloves",
            () -> new RustArmorItem(RustArmorMaterial.HIDE, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "hide_gloves", "cloth_hide", WearSlot.HANDS).armor(2));

    /**
     * Rioter helmet (HEAD slot, 10 armor): does not block the face slot, so a bandana can be worn under it.
     * T-shirt (TORSO slot, 3): any gloves and any chest armor can be worn over it.
     * Hide pants (PANTS slot, 3): any leg armor (LEGS slot) can be worn over them.
     * Hand wraps (HANDS slot, 1): gloves.
     */
    public static final RegistryObject<Item> RIOTER_HELMET = ITEMS.register("rioter_helmet",
            () -> new RustArmorItem(RustArmorMaterial.RIOTER, ArmorItem.Type.HELMET, new Item.Properties(),
                    "rioter_helmet", "buntar", WearSlot.HEAD).armor(10));
    /**
     * Night vision goggles (HEAD slot, 7 armor, no radiation protection): a balaclava (face slot) can be worn under them.
     * N switches them on (see NightVision): a green picture with a night vision effect; worn but off they only narrow the
     * view to a round lens.
     */
    public static final RegistryObject<Item> PNV = ITEMS.register("pnv",
            () -> new RustArmorItem(RustArmorMaterial.RIOTER, ArmorItem.Type.HELMET, new Item.Properties(),
                    "pnv", "pnv", WearSlot.HEAD).armor(7));
    /** Tactical gloves (HANDS slot, 3 armor, 5 radiation protection). Only the item for now: no recoil damping yet. */
    public static final RegistryObject<Item> TACTICAL_GLOVES = ITEMS.register("tactical_gloves",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "tactical_gloves", "pnv", WearSlot.HANDS).armor(3));
    public static final RegistryObject<Item> TSHIRT = ITEMS.register("tshirt",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "tshirt", "buntar", WearSlot.TORSO).armor(3));
    public static final RegistryObject<Item> HIDE_PANTS = ITEMS.register("hide_pants",
            () -> new RustArmorItem(RustArmorMaterial.HIDE, ArmorItem.Type.LEGGINGS, new Item.Properties(),
                    "hide_pants", "buntar", WearSlot.PANTS).armor(3));
    public static final RegistryObject<Item> HAND_WRAPS = ITEMS.register("hand_wraps",
            () -> new RustArmorItem(RustArmorMaterial.BURLAP, ArmorItem.Type.CHESTPLATE, new Item.Properties(),
                    "hand_wraps", "buntar", WearSlot.HANDS).armor(1));

    /** Heavy bulletproof set: blocks the neighbouring slots, slows down, no sprint (see HeavyGear). */
    public static final RegistryObject<Item> HEAVY_HELMET = ITEMS.register("heavy_helmet",
            () -> new RustArmorItem(RustArmorMaterial.HEAVY, ArmorItem.Type.HELMET, new Item.Properties().rarity(Rarity.EPIC),
                    "jager_helmet", "jager", WearSlot.HEAD).armor(25).blocking(WearSlot.FACE));
    public static final RegistryObject<Item> HEAVY_CHESTPLATE = ITEMS.register("heavy_chestplate",
            () -> new RustArmorItem(RustArmorMaterial.HEAVY, ArmorItem.Type.CHESTPLATE, new Item.Properties().rarity(Rarity.EPIC),
                    "jager_chest", "jager", WearSlot.CHEST).armor(25).blocking(WearSlot.TORSO, WearSlot.HANDS));
    /** boots (FEET) may still be worn under the heavy leggings */
    public static final RegistryObject<Item> HEAVY_LEGGINGS = ITEMS.register("heavy_leggings",
            () -> new RustArmorItem(RustArmorMaterial.HEAVY, ArmorItem.Type.LEGGINGS, new Item.Properties().rarity(Rarity.EPIC),
                    "jager_legs", "jager", WearSlot.LEGS).armor(25).blocking(WearSlot.PANTS, WearSlot.LEGS));

    private RustArmorItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        org.apache.logging.log4j.LogManager.getLogger("RustInventory").info("Rust armor items registered: metal_mask, metal_chestplate, metal_kilt, metal_boots, coffee_helmet, roadsign_jacket, work_pants, wooden_helmet, wooden_chest, wooden_legs, wooden_gloves, hoodie, roadsign_gloves, rioter_helmet, tshirt, hide_pants, hand_wraps");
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
            e.accept(WOODEN_HELMET);
            e.accept(WOODEN_CHEST);
            e.accept(WOODEN_LEGS);
            e.accept(WOODEN_GLOVES);
            e.accept(WOLF_HAT);
            e.accept(BANDANA);
            e.accept(HOODIE);
            e.accept(ROADSIGN_GLOVES);
            e.accept(BURLAP_HEADWRAP);
            e.accept(BURLAP_PANTS);
            e.accept(BURLAP_SHIRT);
            e.accept(BURLAP_BOOTS);
            e.accept(HIDE_PONCHO);
            e.accept(HIDE_GLOVES);
            e.accept(RIOTER_HELMET);
            e.accept(PNV);
            e.accept(TACTICAL_GLOVES);
            e.accept(TSHIRT);
            e.accept(HIDE_PANTS);
            e.accept(HAND_WRAPS);
            e.accept(HEAVY_HELMET);
            e.accept(HEAVY_CHESTPLATE);
            e.accept(HEAVY_LEGGINGS);
        }
    }
}
