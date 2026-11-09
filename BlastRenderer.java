package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws the explosion as a camera-facing sprite from a 4x4 sheet (16 frames over the blast's life). */
public class BlastRenderer extends EntityRenderer<BlastEntity> {
    private static final ResourceLocation TEX = new ResourceLocation(RustInventoryMod.MODID,
            "textures/entity/explosion_blast.png");
    /** on-screen size in blocks (the sheet itself is much larger: it is scaled down here) */
    private static final float SIZE = 2.4F;

    public BlastRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(BlastEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        float age = e.tickCount + partial;
        int frame = Math.min(15, (int) (age * 16.0F / BlastEntity.LIFE));
        float u0 = (frame % 4) / 4.0F;
        float v0 = (frame / 4) / 4.0F;
        float u1 = u0 + 0.25F;
        float v1 = v0 + 0.25F;
        ps.pushPose();
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(TEX));
        float s = SIZE / 2.0F;
        vertex(vc, m, n, -s, -s, u0, v1);
        vertex(vc, m, n, s, -s, u1, v1);
        vertex(vc, m, n, s, s, u1, v0);
        vertex(vc, m, n, -s, s, u0, v0);
        ps.popPose();
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float u, float v) {
        vc.vertex(m, x, y, 0.0F).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(0xF000F0).normal(n, 0.0F, 1.0F, 0.0F).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BlastEntity e) {
        return TEX;
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Register {
        @SubscribeEvent
        public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(ExplosiveAmmo.BLAST.get(), BlastRenderer::new);
        }
    }
}
