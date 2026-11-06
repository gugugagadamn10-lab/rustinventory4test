package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public class RustArmorRenderer extends GeoArmorRenderer<RustArmorItem> {
    public RustArmorRenderer(String set) {
        super(new GeoModel<RustArmorItem>() {
            @Override
            public ResourceLocation getModelResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "geo/" + set + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "textures/armor/" + set + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "animations/rust_armor.animation.json");
            }
        });
    }
}
