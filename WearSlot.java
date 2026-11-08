package com.rustinv;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The 7 Rust clothing slots. Menu indices: vanilla armor slots 5..8 are reused, 3 extra slots are appended. */
public enum WearSlot {
    HEAD(5, -1, "head"),
    FACE(46, 0, "face"),
    TORSO(47, 1, "torso"),
    CHEST(6, -1, "chest"),
    HANDS(48, 2, "hands"),
    PANTS(49, 3, "pants"),
    LEGS(7, -1, "legs"),
    FEET(8, -1, "feet");

    /** Body segments: each worn item only protects the segment it is worn on. */
    public enum Segment {
        HEAD("head"), BODY("body"), LEGS("legs");

        public final String id;

        Segment(String id) {
            this.id = id;
        }
    }

    public Segment segment() {
        switch (this) {
            case HEAD:
            case FACE:
                return Segment.HEAD;
            case TORSO:
            case CHEST:
            case HANDS:
                return Segment.BODY;
            default:
                return Segment.LEGS;
        }
    }

    public static final int FIRST_EXTRA_MENU_INDEX = 46;
    public static final int EXTRA_COUNT = 4;

    public final int menuIndex;
    /** index in the extra container, -1 = backed by the vanilla armor slot */
    public final int extraIndex;
    public final String id;

    WearSlot(int menuIndex, int extraIndex, String id) {
        this.menuIndex = menuIndex;
        this.extraIndex = extraIndex;
        this.id = id;
    }

    /** Can an item made for slot `item` be put into this slot? Both leg slots take any leg clothing. */
    public boolean accepts(WearSlot item) {
        return item == this || (this == PANTS && item == LEGS) || (this == LEGS && item == PANTS);
    }

    public boolean isExtra() {
        return extraIndex >= 0;
    }

    public static WearSlot of(ItemStack stack) {
        Item i = stack.getItem();
        if (i instanceof RustArmorItem r) {
            return r.wearSlot();
        }
        if (i instanceof ArmorItem a) {
            switch (a.getType()) {
                case HELMET: return HEAD;
                case CHESTPLATE: return CHEST;
                case LEGGINGS: return LEGS;
                case BOOTS: return FEET;
                default: return null;
            }
        }
        return null;
    }

    public static WearSlot byMenuIndex(int idx) {
        for (WearSlot w : values()) {
            if (w.menuIndex == idx) {
                return w;
            }
        }
        return null;
    }
}
