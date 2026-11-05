package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/** Hold H or the right mouse button over an item: a wheel fills up and then the item is moved. */
public class HoverLoot {
    private int slot = -1;
    private long start;
    private float progress;

    /** True while the hover-loot key (H) or the right mouse button is held. */
    public static boolean holding() {
        long w = Minecraft.getInstance().getWindow().getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_H)
                || GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    /** Call once per frame. Returns true on the frame the wheel is full (move the item now). */
    public boolean tick(int hoveredSlot, boolean hasItem, boolean holding) {
        if (!holding || hoveredSlot < 0 || !hasItem) {
            slot = -1;
            progress = 0;
            return false;
        }
        long now = Util.getMillis();
        if (slot != hoveredSlot) {
            slot = hoveredSlot;
            start = now;
        }
        progress = Math.max(0.06F, Math.min(1.0F, (now - start) / (float) Math.max(50, ClientConfig.HOVER_MS.get())));
        if (progress >= 1.0F) {
            slot = -1;
            progress = 0;
            return true;
        }
        return false;
    }

    public float progress() {
        return progress;
    }

    private static void fan(Matrix4f m, float cx, float cy, float r, float from, float sweep, int segs, int argb) {
        int a = argb >>> 24, rr = (argb >> 16) & 255, gg = (argb >> 8) & 255, bb = argb & 255;
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        b.vertex(m, cx, cy, 0.0F).color(rr, gg, bb, a).endVertex();
        for (int i = segs; i >= 0; i--) { // counter-clockwise on screen so it is never culled
            float ang = from + sweep * i / segs;
            b.vertex(m, cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r, 0.0F).color(rr, gg, bb, a).endVertex();
        }
        Tesselator.getInstance().end();
    }

    /** Draws the filling wheel centred on (cx, cy). */
    public void draw(GuiGraphics g, int cx, int cy) {
        if (progress <= 0.0F) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        float start = (float) (-Math.PI / 2);
        fan(m, cx, cy, 11.0F, 0.0F, (float) (Math.PI * 2), 32, 0xB0000000);
        fan(m, cx, cy, 10.0F, start, (float) (Math.PI * 2) * progress, Math.max(2, (int) (progress * 40)), 0xF0E08A1E);
        fan(m, cx, cy, 6.0F, 0.0F, (float) (Math.PI * 2), 24, 0xE0000000);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        g.pose().popPose();
    }
}
