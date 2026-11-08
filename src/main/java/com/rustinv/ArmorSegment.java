package com.rustinv;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * Armor segment of the player model. Each worn item protects ONLY its own segment:
 * a metal mask (HEAD) never adds armor against hits to the legs, and so on.
 */
public enum ArmorSegment {
    HEAD("head", 0.20F),
    BODY("body", 0.50F),
    LEGS("legs", 0.30F);

    /** Upper bound (fraction of the hitbox height from the feet) of the legs segment. */
    public static final double LEGS_TOP = 0.42D;
    /** Upper bound of the body segment; everything above is the head. */
    public static final double BODY_TOP = 0.83D;

    public final String id;
    /** Chance to be hit when the hit height can't be determined (explosions, cactus, ...). */
    public final float weight;

    ArmorSegment(String id, float weight) {
        this.id = id;
        this.weight = weight;
    }

    /** @param fraction (hitY - feetY) / bbHeight */
    public static ArmorSegment fromHeight(double fraction) {
        if (fraction < LEGS_TOP) return LEGS;
        if (fraction < BODY_TOP) return BODY;
        return HEAD;
    }

    public static ArmorSegment random(RandomSource rnd) {
        float f = rnd.nextFloat();
        float acc = 0F;
        for (ArmorSegment s : values()) {
            acc += s.weight;
            if (f < acc) return s;
        }
        return BODY;
    }

    /** Segment an item protects, or null if it is not armor. */
    public static ArmorSegment of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof RustArmorItem rust) return rust.segment();
        if (stack.getItem() instanceof ArmorItem armor) {
            return switch (armor.getType()) {
                case HELMET -> HEAD;
                case CHESTPLATE -> BODY;
                case LEGGINGS, BOOTS -> LEGS;
            };
        }
        return null;
    }
}
