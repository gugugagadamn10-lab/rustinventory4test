package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** The C4 on the wall: the item icon (jeg:explosive_charge), always facing the camera. */
public class C4Renderer extends EntityRenderer<C4Entity> {
    public C4Renderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(C4Entity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        net.minecraft.world.item.Item item = e.kind() == 1 ? BuildSystem.BEAN_GRENADE.get()
                : (e.kind() == 2 ? BuildSystem.BEAN_SATCHEL.get()
                        : ForgeRegistries.ITEMS.getValue(new ResourceLocation("jeg", "explosive_charge")));
        if (item == null) {
            return;
        }
        ps.pushPose();
        if (e.kind() == 0) {
            ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
            ps.scale(0.6F, 0.6F, 0.6F);
        } else {
            // bean grenades: the 3D model hangs on the wall like an item in an item frame: one fixed direction
            net.minecraft.core.Direction d = e.face();
            ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(d.getStepY() * -90.0F));
            ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - d.toYRot()));
            ps.scale(0.5F, 0.5F, 0.5F);
        }
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(item), ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, ps, buf, e.level(), e.getId());
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(C4Entity e) {
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
    }
}
