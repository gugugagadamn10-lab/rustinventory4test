package com.rustinv;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side of the heavy helmet: screen overlay + no aiming (JEG calls noAim() by reflection through its patched isAiming). */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HeavyClient {
    private static final ResourceLocation BLUR = new ResourceLocation(RustInventoryMod.MODID,
            "textures/misc/pumpkin_blur.png");

    private HeavyClient() {
    }

    /** Called from patched JEG: true = the local player cannot aim (heavy helmet on). */
    public static boolean noAim() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && HeavyGear.helmet(mc.player);
    }

    /** Same place and same way the vanilla pumpkin overlay is drawn. */
    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre e) {
        if (e.getOverlay() != VanillaGuiOverlay.HELMET.type()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getCameraType() != CameraType.FIRST_PERSON || !HeavyGear.helmet(mc.player)) {
            return;
        }
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(BLUR, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
