package com.rustinv;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** "High quality metal" armor tier: between diamond and netherite. */
public enum RustArmorMaterial implements ArmorMaterial {
    HQM("hqm", 40, new int[] {3, 8, 6, 3}, 14, SoundEvents.ARMOR_EQUIP_NETHERITE, 3.0F, 0.05F,
            () -> Ingredient.of(Items.IRON_INGOT));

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
