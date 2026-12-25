package com.rustinv;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(RustInventoryMod.MODID)
public class RustInventoryMod {
    public static final String MODID = "rustinventory";

    public RustInventoryMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        RustArmorItems.register(FMLJavaModLoadingContext.get().getModEventBus());
        ComponentItems.register(FMLJavaModLoadingContext.get().getModEventBus());
        BoatNet.init();
        BoatRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        EliteCrate.register(FMLJavaModLoadingContext.get().getModEventBus());
        WearNet.init();
        CraftNet.init();
        ExplosiveAmmo.register(FMLJavaModLoadingContext.get().getModEventBus());
        BuildSystem.register(FMLJavaModLoadingContext.get().getModEventBus());
        BagNet.init();
        RadNet.init();
        ExplosionFx.init();
        Characters.init();
        NightVision.init();
        ZoneSystem.register(FMLJavaModLoadingContext.get().getModEventBus());
        TreeSystem.register(FMLJavaModLoadingContext.get().getModEventBus());
        MolotovSystem.register(FMLJavaModLoadingContext.get().getModEventBus());
        JunkSystem.register(FMLJavaModLoadingContext.get().getModEventBus());
        AnimatedTools.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
