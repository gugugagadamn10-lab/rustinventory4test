package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The flying bottle: the 3D model of the item (models/item/molotov_3d.json), tumbling end over end. */
public class MolotovRenderer extends EntityRenderer<MolotovEntity> {
    private final ItemRenderer itemRenderer;

    public MolotovRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.itemRenderer = ctx.getItemRenderer();
    }

    @Override
    public void render(MolotovEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(0.0D, 0.125D, 0.0D);
        ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, e.yRotO, e.getYRot()) - 90.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(-(e.tickCount + partial) * 40.0F));
        ps.scale(0.7F, 0.7F, 0.7F);
        this.itemRenderer.renderStatic(e.getItem(), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buf,
                e.level(), e.getId());
        ps.popPose();
        super.render(e, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(MolotovEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Register {
        @SubscribeEvent
        public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(MolotovSystem.THROWN.get(), MolotovRenderer::new);
        }
    }
}
