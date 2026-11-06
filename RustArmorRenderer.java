package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public class RustArmorRenderer extends GeoArmorRenderer<RustArmorItem> {
    public RustArmorRenderer(String set, String texture) {
        super(new GeoModel<RustArmorItem>() {
            @Override
            public ResourceLocation getModelResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "geo/" + set + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "textures/armor/" + texture + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(RustArmorItem item) {
                return new ResourceLocation(RustInventoryMod.MODID, "animations/rust_armor.animation.json");
            }
        });
    }
}
