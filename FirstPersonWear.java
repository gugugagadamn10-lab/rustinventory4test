package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Clothes on the arms in first person. Used by:
 *  - vanilla empty-hand arm (RenderArmEvent below),
 *  - JEG's own arm drawing (patched JEG calls renderArm by reflection after it draws the arm).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FirstPersonWear {
    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("RustInventory");
    private static int logged = 0;
    /** renderRightHand/renderLeftHand fire the event themselves: ignore the nested call we trigger below. */
    private static boolean inside = false;

    private FirstPersonWear() {
    }

    /** Worn Rust items that can have an arm part: the chest armor slot + the 3 extra clothing slots. */
    private static List<ItemStack> worn(AbstractClientPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!chest.isEmpty() && chest.getItem() instanceof RustArmorItem) {
            out.add(chest);
        }
        ItemStack[] extra = ClientWear.get(p.getId());
        if (extra != null) {
            for (ItemStack s : extra) {
                if (s != null && !s.isEmpty() && s.getItem() instanceof RustArmorItem) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    /**
     * Called through reflection from patched JEG after it drew an arm. JEG's animated (GeckoLib) guns draw the arm
     * model themselves and never fire RenderArmEvent, so the clothes are drawn here. The older non-animated path
     * (RenderUtil.renderFirstPersonArm) goes through PlayerRenderer.renderRightHand, which already fired the event
     * and drew the clothes: skip those calls.
     */
    public static void renderArm(Object player, Object arm, Object poseStack, Object buffers, int light) {
        if (!(player instanceof AbstractClientPlayer p) || !(arm instanceof HumanoidArm a)
                || !(poseStack instanceof PoseStack ps) || !(buffers instanceof MultiBufferSource buf)) {
            return;
        }
        boolean animated = StackWalker.getInstance().walk(fr -> fr.map(StackWalker.StackFrame::getClassName)
                .filter(n -> n.startsWith("ttv.migami.jeg.") && !n.endsWith("RustWearHook")).findFirst()
                .orElse("").endsWith("AnimatedGunRenderer"));
        if (animated && !worn(p).isEmpty()) {
            draw(p, a, ps, buf, light);
        }
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onArm(RenderArmEvent e) {
        if (inside) {
            return;
        }
        AbstractClientPlayer p = e.getPlayer();
        if (worn(p).isEmpty()) {
            return;
        }
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer pr)) {
            return;
        }
        e.setCanceled(true);
        inside = true;
        try {
            if (e.getArm() == HumanoidArm.RIGHT) {
                pr.renderRightHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), p);
            } else {
                pr.renderLeftHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), p);
            }
        } finally {
            inside = false;
        }
        draw(p, e.getArm(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void draw(AbstractClientPlayer p, HumanoidArm arm, PoseStack ps, MultiBufferSource buf, int light) {
        List<ItemStack> list = worn(p);
        if (logged < 6) {
            logged++;
            LOG.info("[first-person wear] draw arm=" + arm + " worn=" + list.size());
        }
        if (list.isEmpty() || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer pr)) {
            return;
        }
        for (ItemStack s : list) {
            RustArmorItem ai = (RustArmorItem) s.getItem();
            HumanoidModel<?> model = IClientItemExtensions.of(s).getHumanoidArmorModel(p, s, ai.getEquipmentSlot(),
                    pr.getModel());
            if (model == null) {
                continue;
            }
            pr.getModel().copyPropertiesTo((HumanoidModel) model);
            ResourceLocation tex = new ResourceLocation(RustInventoryMod.MODID,
                    "textures/armor/" + ai.textureName() + ".png");
            RustArmorRenderer.onlyArm = arm;
            if (logged < 12) {
                logged++;
                LOG.info("[first-person wear] render " + ai.geoName() + " with " + model.getClass().getSimpleName());
            }
            try {
                model.renderToBuffer(ps, buf.getBuffer(RenderType.armorCutoutNoCull(tex)), light,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            } catch (RuntimeException ex) {
                if (WARNED.add(ai.geoName())) {
                    org.apache.logging.log4j.LogManager.getLogger("RustInventory")
                            .error("Cannot render first-person item " + ai.geoName(), ex);
                }
            } finally {
                RustArmorRenderer.onlyArm = null;
            }
        }
        // GeckoLib draws into the game's main buffer source. JEG sets up its own view-model projection while it draws
        // the hands, so our geometry must be flushed right now (inside that projection), not later.
        if (buf instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
    }
}
