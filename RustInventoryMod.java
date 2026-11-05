package com.rustinv;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(RustInventoryMod.MODID)
public class RustInventoryMod {
    public static final String MODID = "rustinventory";

    public RustInventoryMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }
}
