package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a barrel of a junk pile from the Blockbench model of its variant (white: bochka1.json, blue: bochka2.json, in
 * assets/rustinventory/junk/). The game itself cannot load these models (see JunkModel), so they are drawn by the mod;
 * the textures are in the block atlas (textures/block/texturebochka1.png and 2).
 */
public class JunkBarrelRenderer extends EntityRenderer<JunkBarrelEntity> {
    private static final ResourceLocation MODEL_WHITE = new ResourceLocation(RustInventoryMod.MODID,
            "junk/bochka1.json");
    private static final ResourceLocation MODEL_BLUE = new ResourceLocation(RustInventoryMod.MODID,
            "junk/bochka2.json");
    private static final ResourceLocation TEX_WHITE = new ResourceLocation(RustInventoryMod.MODID,
            "block/texturebochka1");
    private static final ResourceLocation TEX_BLUE = new ResourceLocation(RustInventoryMod.MODID,
            "block/texturebochka2");

    public JunkBarrelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(JunkBarrelEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        boolean white = e.variant() == 0;
        List<float[]> quads = JunkModel.get(white ? MODEL_WHITE : MODEL_BLUE);
        if (quads.isEmpty()) {
            return;
        }
        TextureAtlasSprite sp = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(white ? TEX_WHITE : TEX_BLUE);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(90.0F * e.turn()));
        JunkModel.draw(quads, sp, ps, vc, light);
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(JunkBarrelEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
