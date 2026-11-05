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
    private static final int LIME = 0xFF8CD326;
    private static final int DARK = 0xE02B3A12;
    private static final int RING = 0xB0000000;

    private final java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
    private final java.util.Map<Integer, Long> recent = new java.util.HashMap<>();
    private long headStart;
    private float progress;

    /** True while the hover-loot key (H) or the right mouse button is held. */
    public static boolean holding() {
        long w = Minecraft.getInstance().getWindow().getWindow();
        return InputConstants.isKeyDown(w, GLFW.GLFW_KEY_H)
                || GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    /**
     * Call once per frame. While the key is held, hovered items join a queue. The queue keeps running even after
     * the mouse moves away or the key is released; each item takes hoverLootMs and is then passed to onDone.
     */
    public void update(int hoveredSlot, boolean hasItem, boolean holding,
            java.util.function.IntPredicate stillValid, java.util.function.IntConsumer onDone) {
        long now = Util.getMillis();
        recent.values().removeIf(t -> now - t > 600L);
        if (holding && hoveredSlot >= 0 && hasItem && !queue.contains(hoveredSlot)
                && !recent.containsKey(hoveredSlot) && queue.size() < 60) {
            if (queue.isEmpty()) {
                headStart = now;
            }
            queue.addLast(hoveredSlot);
        }
        while (!queue.isEmpty() && !stillValid.test(queue.peekFirst())) {
            queue.pollFirst();
            headStart = now;
        }
        if (queue.isEmpty()) {
            progress = 0.0F;
            return;
        }
        float p = (now - headStart) / (float) Math.max(50, ClientConfig.HOVER_MS.get());
        if (p >= 1.0F) {
            int head = queue.pollFirst();
            recent.put(head, now);
            progress = 0.0F;
            headStart = now;
            onDone.accept(head);
        } else {
            progress = Math.max(0.05F, p);
        }
    }

    public boolean isQueued() {
        return !queue.isEmpty();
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

    /** Draws a Rust-style green marker on every queued item; the first one fills up. */
    public void draw(GuiGraphics g, java.util.Map<Integer, int[]> centers) {
        if (queue.isEmpty()) {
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
        float top = (float) (-Math.PI / 2);
        float full = (float) (Math.PI * 2);
        boolean first = true;
        for (int idx : queue) {
            int[] c = centers.get(idx);
            if (c == null) {
                first = false;
                continue;
            }
            fan(m, c[0], c[1], 10.0F, 0.0F, full, 32, RING);
            if (first) {
                fan(m, c[0], c[1], 8.5F, 0.0F, full, 32, DARK);
                fan(m, c[0], c[1], 8.5F, top, full * progress, Math.max(2, (int) (progress * 40)), LIME);
            } else {
                fan(m, c[0], c[1], 8.5F, 0.0F, full, 32, LIME);
                fan(m, c[0], c[1], 3.0F, 0.0F, full, 16, DARK);
            }
            first = false;
        }
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        g.pose().popPose();
    }
}
