package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Draws a barrel of a junk pile with the model of the variant (white: bochka1.json, blue: bochka2.json). The models are
 * registered in BuildClient.ModBus, like the models of the buildings; the centre of a model is at (8, 0, 8) px.
 */
public class JunkBarrelRenderer extends EntityRenderer<JunkBarrelEntity> {
    public static final ResourceLocation WHITE = new ResourceLocation(RustInventoryMod.MODID, "junk/bochka1");
    public static final ResourceLocation BLUE = new ResourceLocation(RustInventoryMod.MODID, "junk/bochka2");

    public JunkBarrelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(JunkBarrelEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(e.variant() == 0 ? WHITE : BLUE);
        if (m == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(90.0F * e.turn()));
        ps.translate(-0.5D, 0.0D, -0.5D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(JunkBarrelEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
