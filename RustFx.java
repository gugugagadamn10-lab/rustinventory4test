package com.rustinv;

import java.lang.reflect.Method;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** Shared screen effects: fade-in, dark green tint, blur of the world behind the menu. */
public final class RustFx {
    private static final long FADE_MS = 180L;
    private static Method loadEffect;
    private static boolean blurActive = false;

    private RustFx() {
    }

    public static float fade(long openedAt) {
        float t = Math.min(1.0F, (Util.getMillis() - openedAt) / (float) FADE_MS);
        return 1.0F - (1.0F - t) * (1.0F - t); // ease-out
    }

    public static void tint(GuiGraphics g, int w, int h, float fade) {
        float d = ClientConfig.BG_DIM.get() / 100.0F;
        if (d <= 0.0F) {
            return;
        }
        // flat light dim (like a dialogue screen), no heavy gradient
        g.fill(0, 0, w, h, ((int) (255 * d * fade) << 24) | 0x08240E);
    }

    public static void blurOn() {
        if (!ClientConfig.BG_BLUR.get()) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (loadEffect == null) {
                loadEffect = ObfuscationReflectionHelper.findMethod(GameRenderer.class, "m_109128_", ResourceLocation.class);
            }
            loadEffect.invoke(mc.gameRenderer, new ResourceLocation(RustInventoryMod.MODID, "shaders/post/rust_blur.json"));
            blurActive = true;
        } catch (Throwable ignored) {
            blurActive = false;
        }
    }

    public static void blurOff() {
        if (!blurActive) {
            return;
        }
        blurActive = false;
        try {
            Minecraft.getInstance().gameRenderer.shutdownEffect();
        } catch (Throwable ignored) {
        }
    }
}
