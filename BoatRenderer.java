package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class BoatRenderer extends GeoEntityRenderer<RustBoat> {
    public BoatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model());
        this.shadowRadius = 1.0F;
    }

    /** Model front is +z (bow), motor at -z, so rotate by -yaw. */
    @Override
    protected void applyRotations(RustBoat boat, PoseStack ps, float ageInTicks, float rotationYaw, float partialTick) {
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, boat.yRotO, boat.getYRot())));
    }

    @Override
    public void render(RustBoat e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.scale(RustBoat.SCALE, RustBoat.SCALE, RustBoat.SCALE);
        super.render(e, yaw, pt, ps, buf, light);
        ps.popPose();
    }

    public static class Model extends GeoModel<RustBoat> {
        @Override
        public ResourceLocation getModelResource(RustBoat a) {
            return new ResourceLocation(RustInventoryMod.MODID, "geo/boat.geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(RustBoat a) {
            return new ResourceLocation(RustInventoryMod.MODID, "textures/entity/boat.png");
        }

        @Override
        public ResourceLocation getAnimationResource(RustBoat a) {
            return new ResourceLocation(RustInventoryMod.MODID, "animations/boat.animation.json");
        }
    }
}
