package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** The files of the salvaged axe for GeckoLib. */
public class SalvagedAxeModel extends GeoModel<SalvagedAxeItem> {
    @Override
    public ResourceLocation getModelResource(SalvagedAxeItem item) {
        return new ResourceLocation(RustInventoryMod.MODID, "geo/salvaged_axe.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(SalvagedAxeItem item) {
        return new ResourceLocation(RustInventoryMod.MODID, "textures/item/salvaged_axe.png");
    }

    @Override
    public ResourceLocation getAnimationResource(SalvagedAxeItem item) {
        return new ResourceLocation(RustInventoryMod.MODID, "animations/salvaged_axe.animation.json");
    }
}
