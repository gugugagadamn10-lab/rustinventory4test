package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public class RustArmorRenderer extends GeoArmorRenderer<RustArmorItem> {
    /** First-person mode: when set, only the bone of this arm is drawn (everything else is skipped). */
    public static volatile HumanoidArm onlyArm = null;

    @Override
    public void renderRecursively(PoseStack poseStack, RustArmorItem animatable, GeoBone bone, RenderType renderType,
            MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
            int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        HumanoidArm only = onlyArm;
        if (only != null) {
            String n = bone.getName();
            String keep = only == HumanoidArm.RIGHT ? "armorRightArm" : "armorLeftArm";
            if (n.startsWith("armor") && !n.equals(keep)) {
                return;
            }
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }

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
