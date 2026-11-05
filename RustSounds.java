package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.registries.ForgeRegistries;

/** Sound played when hover loot moves an item; depends on what the item is made of. */
public final class RustSounds {
    private static long last = 0L;

    private RustSounds() {
    }

    public static void play(ItemStack st) {
        if (st.isEmpty() || Minecraft.getInstance().player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - last < 40L) {
            return;
        }
        last = now;
        SoundEvent ev;
        float vol = 0.5F;
        float pitch = 1.0F;
        Item it = st.getItem();
        String id = String.valueOf(ForgeRegistries.ITEMS.getKey(it));
        if (it instanceof BlockItem bi) {
            SoundType t = bi.getBlock().defaultBlockState().getSoundType();
            ev = t.getStepSound();
            vol = Math.min(1.0F, t.getVolume() * 0.7F);
            pitch = t.getPitch();
        } else if (it instanceof ArmorItem ai) {
            ev = ai.getMaterial().getEquipSound();
        } else if (it instanceof TieredItem) {
            ev = SoundEvents.ARMOR_EQUIP_CHAIN;
        } else if (has(id, "ingot", "scrap", "metal", "nugget", "iron", "gold", "steel", "copper", "ammo", "rocket", "gun")) {
            ev = SoundEvents.ARMOR_EQUIP_IRON;
        } else if (has(id, "ore", "raw_", "coal", "diamond", "emerald", "quartz", "flint", "stone", "cobble", "gravel", "sulfur", "lapis")) {
            ev = SoundEvents.STONE_STEP;
        } else if (has(id, "plank", "log", "stick", "wood", "bark")) {
            ev = SoundEvents.WOOD_STEP;
        } else if (has(id, "leather", "hide", "rabbit")) {
            ev = SoundEvents.ARMOR_EQUIP_LEATHER;
        } else if (has(id, "wool", "string", "cloth", "fabric", "bandage")) {
            ev = SoundEvents.WOOL_STEP;
        } else if (has(id, "sand", "dirt", "clay")) {
            ev = SoundEvents.GRAVEL_STEP;
        } else {
            ev = SoundEvents.BUNDLE_INSERT;
            vol = 0.6F;
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, vol));
    }

    private static boolean has(String id, String... keys) {
        for (String k : keys) {
            if (id.contains(k)) {
                return true;
            }
        }
        return false;
    }
}
