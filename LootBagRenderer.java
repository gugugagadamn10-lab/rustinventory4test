package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

/** the loot bag left by a destroyed box (model build/loot_bag, centred on x -8 px, z -8 px) */
public class LootBagRenderer extends EntityRenderer<LootBagEntity> {
    public static final ResourceLocation MODEL = new ResourceLocation(RustInventoryMod.MODID, "build/loot_bag");

    public LootBagRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(LootBagEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(MODEL);
        if (m == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.translate(0.5D, 0.0D, 0.5D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(LootBagEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
