package com.rustinv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** radial building-plan menu: icons sit on the ring texture, hover + LMB picks a piece */
public final class PlanWheelScreen extends Screen {
    public record Entry(String name, String desc, String cost, String icon) {
    }

    private static final ResourceLocation RING = new ResourceLocation(RustInventoryMod.MODID, "textures/gui/wheel_ring.png");
    private final List<Entry> entries;
    private final IntConsumer onPick;
    private final int current;
    private int hover = -1;
    private final long opened = net.minecraft.Util.getMillis();
    private float anim = 1.0F;

    public PlanWheelScreen(List<Entry> entries, int current, IntConsumer onPick) {
        super(Component.empty());
        this.entries = entries;
        this.current = current;
        this.onPick = onPick;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int size() {
        return (int) (Math.min(this.width, this.height) * 0.86F);
    }

    private int slotAt(double mx, double my) {
        double dx = mx - this.width / 2.0D;
        double dy = my - this.height / 2.0D;
        double r = Math.sqrt(dx * dx + dy * dy);
        double s = size() / 2.0D;
        if (r < s * 0.5D || r > s * 1.02D) {
            return -1;
        }
        int n = entries.size();
        double a = Math.atan2(dx, -dy); // 0 = up, clockwise
        if (a < 0) {
            a += Math.PI * 2;
        }
        double seg = Math.PI * 2 / n;
        return (int) Math.floor((a + seg / 2) / seg) % n;
    }

    private void wedge(GuiGraphics g, int slot, double r0, double r1, int argb) {
        int n = entries.size();
        double seg = Math.PI * 2 / n;
        double a0 = slot * seg - seg / 2;
        double a1 = a0 + seg;
        float a = (argb >>> 24 & 255) / 255F, rr = (argb >> 16 & 255) / 255F, gg = (argb >> 8 & 255) / 255F, bb = (argb & 255) / 255F;
        double cx = this.width / 2.0D, cy = this.height / 2.0D;
        a *= anim;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bf = Tesselator.getInstance().getBuilder();
        bf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int steps = 14;
        for (int i = 0; i <= steps; i++) {
            double t = a0 + (a1 - a0) * i / steps;
            double sx = Math.sin(t), sy = -Math.cos(t);
            bf.vertex(m, (float) (cx + sx * r0), (float) (cy + sy * r0), 0).color(rr, gg, bb, a).endVertex();
            bf.vertex(m, (float) (cx + sx * r1), (float) (cy + sy * r1), 0).color(rr, gg, bb, a).endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    private void disc(GuiGraphics g, double r, int argb) {
        float a = (argb >>> 24 & 255) / 255F, rr = (argb >> 16 & 255) / 255F, gg = (argb >> 8 & 255) / 255F, bb = (argb & 255) / 255F;
        a *= anim;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bf = Tesselator.getInstance().getBuilder();
        bf.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float cx = this.width / 2.0F, cy = this.height / 2.0F;
        bf.vertex(m, cx, cy, 0).color(rr, gg, bb, a).endVertex();
        for (int i = 0; i <= 48; i++) {
            double t = Math.PI * 2 * i / 48;
            bf.vertex(m, (float) (cx + Math.sin(t) * r), (float) (cy - Math.cos(t) * r), 0).color(rr, gg, bb, a)
                    .endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hover = slotAt(mx, my);
        float t = Math.min(1.0F, (net.minecraft.Util.getMillis() - opened) / 170.0F);
        anim = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        g.pose().pushPose();
        float sc = 0.82F + 0.18F * anim;
        g.pose().translate(this.width / 2.0F, this.height / 2.0F, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.pose().translate(-this.width / 2.0F, -this.height / 2.0F, 0.0F);
        int sz = size();
        int x0 = this.width / 2 - sz / 2, y0 = this.height / 2 - sz / 2;
        double outer = sz / 2.0D, inner = outer * 0.5D;
        // the white ring, then the red wedge of the hovered (or current) piece on top of it
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.96F * anim);
        g.blit(RING, x0, y0, 0, 0, sz, sz, sz, sz);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (hover >= 0) {
            wedge(g, hover, inner, outer, 0xFFD14B37);
        } else if (current >= 0) {
            wedge(g, current, inner, outer, 0x80D14B37);
        }
        disc(g, inner * 0.97D, 0xE6262626);
        int n = entries.size();
        double rad = outer * 0.75D;
        int is = (int) (sz * 0.13F);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int ix = (int) (this.width / 2 + Math.sin(a) * rad) - is / 2;
            int iy = (int) (this.height / 2 - Math.cos(a) * rad) - is / 2;
            ResourceLocation tex = new ResourceLocation(RustInventoryMod.MODID, "textures/gui/wheel_" + entries.get(i).icon() + ".png");
            boolean on = i == hover;
            if (on) {
                RenderSystem.setShaderColor(1F, 1F, 1F, anim);
            } else if (i == current && hover < 0) {
                RenderSystem.setShaderColor(0.82F, 0.29F, 0.22F, anim);
            } else {
                RenderSystem.setShaderColor(0.32F, 0.32F, 0.32F, anim);
            }
            g.blit(tex, ix, iy, 0, 0, is, is, is, is);
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        Entry e = hover >= 0 ? entries.get(hover) : (current >= 0 ? entries.get(current) : null);
        if (e != null && anim > 0.55F) {
            int cx = this.width / 2;
            int cy = this.height / 2;
            g.drawCenteredString(this.font, e.name(), cx, cy - 24, 0xFFFFFF);
            g.drawCenteredString(this.font, e.cost(), cx, cy - 10, 0xE8E8E8);
            int w = (int) (inner * 1.6D);
            int yy = cy + 4;
            for (var line : this.font.split(Component.literal(e.desc()), w)) {
                g.drawCenteredString(this.font, line, cx, yy, 0xB8B8B8);
                yy += 10;
            }
        }
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0) {
            int s = slotAt(mx, my);
            if (s >= 0) {
                onPick.accept(s);
                Minecraft.getInstance().setScreen(null);
                return true;
            }
        }
        return super.mouseClicked(mx, my, btn);
    }
}
