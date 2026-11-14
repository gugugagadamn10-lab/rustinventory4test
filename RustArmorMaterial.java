package com.rustinv;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** "High quality metal" armor tier: same stats as iron armor. */
public enum RustArmorMaterial implements ArmorMaterial {
    HQM("hqm", 15, new int[] {2, 6, 5, 2}, 9, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT)),
    WOOD("wood", 6, new int[] {1, 3, 2, 1}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(net.minecraft.tags.ItemTags.PLANKS)),
    /** coffee can helmet: weak scrap helmet */
    COFFEE("coffee", 8, new int[] {1, 0, 0, 0}, 6, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_NUGGET)),
    /** road sign pants: light scrap pants */
    ROAD_PANTS("road_pants", 8, new int[] {0, 0, 2, 0}, 6, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_NUGGET)),
    HOODIE("hoodie", 8, new int[] {0, 2, 0, 0}, 10, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    WOLF("wolf", 8, new int[] {1, 0, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    BANDANA("bandana", 5, new int[] {1, 0, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    /** heavy bulletproof armor: protection is handled per body segment, only durability matters here */
    /** burlap clothes and hide gear: only durability matters (protection comes from armorPoints) */
    BURLAP("burlap", 6, new int[] {0, 0, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.WHEAT)),
    HIDE("hide", 8, new int[] {0, 0, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(Items.LEATHER)),
    /** rioter helmet: scrap metal, only durability matters (protection comes from armorPoints) */
    RIOTER("rioter", 10, new int[] {0, 0, 0, 0}, 6, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_NUGGET)),
    HEAVY("heavy", 60, new int[] {0, 0, 0, 0}, 5, SoundEvents.ARMOR_EQUIP_NETHERITE, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT)),
    ROADSIGN_GLOVES("roadsign_gloves", 12, new int[] {0, 1, 0, 0}, 9, SoundEvents.ARMOR_EQUIP_IRON, 0.0F, 0.0F,
            () -> Ingredient.of(Items.IRON_INGOT)),
    /** gloves use the chestplate slot index of the material: keep it tiny. */
    WOOD_GLOVES("wood_gloves", 5, new int[] {0, 1, 0, 0}, 8, SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F,
            () -> Ingredient.of(net.minecraft.tags.ItemTags.PLANKS));

    private static final int[] BASE_DURABILITY = {11, 16, 15, 13}; // helmet, chest, legs, boots (ArmorItem.Type order)

    private final String name;
    private final int durabilityMultiplier;
    private final int[] protection; // helmet, chest, legs, boots
    private final int enchantability;
    private final SoundEvent sound;
    private final float toughness;
    private final float knockback;
    private final Supplier<Ingredient> repair;

    RustArmorMaterial(String name, int mult, int[] prot, int ench, SoundEvent sound, float tough, float kb,
            Supplier<Ingredient> repair) {
        this.name = name;
        this.durabilityMultiplier = mult;
        this.protection = prot;
        this.enchantability = ench;
        this.sound = sound;
        this.toughness = tough;
        this.knockback = kb;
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
