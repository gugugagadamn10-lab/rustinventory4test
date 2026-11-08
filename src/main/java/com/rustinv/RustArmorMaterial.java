package com.rustinv;

import java.util.function.Supplier;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Armor materials. {@code protection} is the SEGMENT armor of the item, indexed by
 * {@code ArmorItem.Type.ordinal()}: {helmet, chestplate, leggings, boots}.
 * The real damage reduction is applied per hit segment in {@link SegmentArmor};
 * {@link RustArmorItem} strips the vanilla ARMOR attribute so nothing is counted twice.
 *
 * Balance (head / body / legs):
 *   HQM            mask 14 (head) | chestplate 15 (body) | kilt 10 (legs) | boots 4 (legs)
 *   WOOD           helmet 9 (head) | chest 6 (body) | legs 5 (legs)
 *   COFFEE         helmet 12 (head)
 *   ROADSIGN       jacket 13 (body)
 *   ROAD_PANTS     work pants 4 (legs)
 *   HOODIE         3 (body)
 *   ROADSIGN_GLOVES 3 (body)
 *   WOOD_GLOVES    2 (body)
 */
public enum RustArmorMaterial implements ArmorMaterial {
    HQM("hqm", 15, new int[]{14, 15, 10, 4}, 9, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT)),
    WOOD("wood", 6, new int[]{9, 6, 5, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(ItemTags.PLANKS)),
    // NOTE: repair ingredients for COFFEE / ROAD_PANTS / HOODIE were reconstructed from SRG
    // field ids (f_42749_, f_42454_); verify against your original if repair matters.
    COFFEE("coffee", 8, new int[]{12, 0, 0, 0}, 6, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    ROAD_PANTS("road_pants", 8, new int[]{0, 0, 4, 0}, 6, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    HOODIE("hoodie", 8, new int[]{0, 3, 0, 0}, 10, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    ROADSIGN_GLOVES("roadsign_gloves", 12, new int[]{0, 3, 0, 0}, 9, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT)),
    WOOD_GLOVES("wood_gloves", 5, new int[]{0, 2, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(ItemTags.PLANKS)),
    /** NEW: jacket made of road signs (previously reused the HQM chestplate stats). */
    ROADSIGN("roadsign", 15, new int[]{0, 13, 0, 0}, 9, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT));

    /** helmet, chestplate, leggings, boots */
    private static final int[] BASE_DURABILITY = {11, 16, 15, 13};

    private final String name;
    private final int durabilityMultiplier;
    private final int[] protection;
    private final int enchantability;
    private final SoundEvent sound;
    private final float toughness;
    private final float knockback;
    private final Supplier<Ingredient> repair;

    RustArmorMaterial(String name, int durabilityMultiplier, int[] protection, int enchantability,
                      SoundEvent sound, float toughness, float knockback, Supplier<Ingredient> repair) {
        this.name = name;
        this.durabilityMultiplier = durabilityMultiplier;
        this.protection = protection;
        this.enchantability = enchantability;
        this.sound = sound;
        this.toughness = toughness;
        this.knockback = knockback;
        this.repair = repair;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return BASE_DURABILITY[type.ordinal()] * durabilityMultiplier;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return protection[type.ordinal()];
    }

    @Override
    public int getEnchantmentValue() {
        return enchantability;
    }

    @Override
    public SoundEvent getEquipSound() {
        return sound;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repair.get();
    }

    @Override
    public String getName() {
        return RustInventoryMod.MODID + ":" + name;
    }

    @Override
    public float getToughness() {
        return toughness;
    }

    @Override
    public float getKnockbackResistance() {
        return knockback;
    }
}
