package com.rustinv;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;

/** Physical clothing slots of the Rust-style inventory (4 vanilla armor slots + 4 extra ones). */
public enum WearSlot {
    //   menuIndex, extraIndex, id
    HEAD(5, -1, "head"),
    FACE(46, 0, "face"),
    TORSO(47, 1, "torso"),
    CHEST(6, -1, "chest"),
    HANDS(48, 2, "hands"),
    PANTS(49, 3, "pants"),
    LEGS(7, -1, "legs"),
    FEET(8, -1, "feet");

    public static final int FIRST_EXTRA_MENU_INDEX = 46;
    public static final int EXTRA_COUNT = 4;

    public final int menuIndex;
    public final int extraIndex;
    public final String id;

    WearSlot(int menuIndex, int extraIndex, String id) {
        this.menuIndex = menuIndex;
        this.extraIndex = extraIndex;
        this.id = id;
    }

    public boolean accepts(WearSlot other) {
        return other == this
                || (this == PANTS && other == LEGS)
                || (this == LEGS && other == PANTS);
    }

    public boolean isExtra() {
        return extraIndex >= 0;
    }

    /** Which part of the character model this slot belongs to (head / body / legs). */
    public ArmorSegment segment() {
        return switch (this) {
            case HEAD, FACE -> ArmorSegment.HEAD;
            case TORSO, CHEST, HANDS -> ArmorSegment.BODY;
            case PANTS, LEGS, FEET -> ArmorSegment.LEGS;
        };
    }

    public static WearSlot of(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof RustArmorItem rust) {
            return rust.wearSlot();
        }
        if (item instanceof ArmorItem armor) {
            return switch (armor.getType()) {
                case HELMET -> HEAD;
                case CHESTPLATE -> CHEST;
                case LEGGINGS -> LEGS;
                case BOOTS -> FEET;
            };
        }
        return null;
    }

    public static WearSlot byMenuIndex(int index) {
        for (WearSlot s : values()) {
            if (s.menuIndex == index) return s;
        }
        return null;
    }
}
