package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Sounds of the building system (files: sounds/wall_fall_*.ogg, entries: sounds.json). */
public final class BuildSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,
            RustInventoryMod.MODID);

    public static final RegistryObject<SoundEvent> FALL_WOOD = reg("build.wall_fall_wood", "wall_fall_wood");
    public static final RegistryObject<SoundEvent> FALL_STONE = reg("build.wall_fall_stone", "wall_fall_stone");
    public static final RegistryObject<SoundEvent> FALL_METAL = reg("build.wall_fall_metal", "wall_fall_metal");

    private BuildSounds() {
    }

    private static RegistryObject<SoundEvent> reg(String id, String file) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(
                new ResourceLocation(RustInventoryMod.MODID, file)));
    }

    /** the sound of a destroyed piece of this tier (0 wood, 1 stone, 2 metal) */
    public static SoundEvent fall(int tier) {
        return tier <= 0 ? FALL_WOOD.get() : (tier == 1 ? FALL_STONE.get() : FALL_METAL.get());
    }
}
