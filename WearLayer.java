package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Draws the face/torso/hands clothing (the 3 extra slots) on top of the vanilla armor layer. */
public class WearLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public WearLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limbSwing,
            float limbSwingAmount, float partial, float age, float yaw, float pitch) {
        ItemStack[] st = ClientWear.get(p.getId());
        if (st == null) {
            return;
        }
        for (ItemStack s : st) {
            if (s == null || s.isEmpty() || !(s.getItem() instanceof RustArmorItem ai)) {
                continue;
            }
            HumanoidModel<?> model = IClientItemExtensions.of(s).getHumanoidArmorModel(p, s, ai.getEquipmentSlot(),
                    getParentModel());
            if (model == null) {
                continue;
            }
            getParentModel().copyPropertiesTo((HumanoidModel) model);
            ResourceLocation tex = new ResourceLocation(RustInventoryMod.MODID,
                    "textures/armor/" + ai.textureName() + ".png");
            model.renderToBuffer(ps, buf.getBuffer(RenderType.armorCutoutNoCull(tex)), light,
                    OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
