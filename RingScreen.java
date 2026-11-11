package com.rustinv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/**
 * The Rust-style radial menu: a cream ring, the hovered sector turns red, a dark centre circle shows the name,
 * a description and an optional line (cost). Click on a sector picks it. Used by the building plan and the hammer.
 */
public class RingScreen extends Screen {
    public record Entry(String name, String desc, String extra) {
    }

    private static final float R_IN = 70.0F;
    private static final float R_OUT = 125.0F;

    private final List<Entry> entries;
    private final int current;
    private final IntConsumer onPick;

    public RingScreen(List<Entry> entries, int current, IntConsumer onPick) {
        super(Component.empty());
        this.entries = entries;
        this.current = current;
        this.onPick = onPick;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int hovered(double mx, double my) {
        double dx = mx - this.width / 2.0D;
        double dy = my - this.height / 2.0D;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < R_IN || dist > R_OUT + 14) {
            return -1;
        }
        int n = this.entries.size();
        double a = Math.toDegrees(Math.atan2(dx, -dy)); // 0 = straight up, clockwise
        if (a < 0) {
            a += 360.0D;
        }
        double sector = 360.0D / n;
        return (int) ((a + sector / 2.0D) % 360.0D / sector);
    }

    private static void disc(Matrix4f m, float cx, float cy, float r, float cr, float cg, float cb, float ca) {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(m, cx, cy, 0).color(cr, cg, cb, ca).endVertex();
        for (int s = 0; s <= 48; s++) {
            double a = Math.PI * 2.0D * s / 48.0D;
            bb.vertex(m, cx + (float) Math.sin(a) * r, cy - (float) Math.cos(a) * r, 0).color(cr, cg, cb, ca)
                    .endVertex();
        }
        BufferUploader.drawWithShader(bb.end());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, this.width, this.height, 0x70000000);
        int n = this.entries.size();
        int hov = this.hovered(mx, my);
        float cx = this.width / 2.0F;
        float cy = this.height / 2.0F;
        double sector = 360.0D / n;
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        for (int i = 0; i < n; i++) {
            double a0 = Math.toRadians(i * sector - sector / 2.0D + 1.5D);
            double a1 = Math.toRadians(i * sector + sector / 2.0D - 1.5D);
            boolean h = i == hov;
            boolean cur = i == this.current && hov < 0;
            float r = h || cur ? 0.80F : 0.96F;
            float gg = h || cur ? 0.22F : 0.90F;
            float b = h || cur ? 0.12F : 0.85F;
            float ro = h ? R_OUT + 8 : R_OUT;
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            int steps = 20;
            for (int s = 0; s <= steps; s++) {
                double a = a0 + (a1 - a0) * s / steps;
                float sx = (float) Math.sin(a);
                float sy = (float) -Math.cos(a);
                bb.vertex(m, cx + sx * R_IN, cy + sy * R_IN, 0).color(r, gg, b, 0.95F).endVertex();
                bb.vertex(m, cx + sx * ro, cy + sy * ro, 0).color(r, gg, b, 0.95F).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        }
        // dark centre circle
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        disc(m, cx, cy, R_IN - 6, 0.10F, 0.10F, 0.10F, 0.80F);
        RenderSystem.disableBlend();
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(i * sector);
            int lx = (int) (cx + Math.sin(a) * (R_IN + R_OUT) / 2.0D);
            int ly = (int) (cy - Math.cos(a) * (R_IN + R_OUT) / 2.0D);
            int col = i == hov ? 0xFFFFFFFF : 0xFFB02A15;
            g.drawCenteredString(this.font, this.entries.get(i).name(), lx, ly - 4, col);
        }
        Entry e = this.entries.get(hov >= 0 ? hov : Math.max(0, Math.min(n - 1, this.current)));
        g.pose().pushPose();
        g.pose().translate(cx, cy - 26, 0);
        g.pose().scale(1.5F, 1.5F, 1.0F);
        g.drawCenteredString(this.font, e.name(), 0, 0, 0xFFFFFFFF);
        g.pose().popPose();
        // description wrapped to the circle
        int y = (int) cy - 8;
        for (var line : this.font.split(Component.literal(e.desc()), 100)) {
            g.drawCenteredString(this.font, line, (int) cx, y, 0xFFAAAAAA);
            y += 10;
        }
        if (e.extra() != null && !e.extra().isEmpty()) {
            g.drawCenteredString(this.font, e.extra(), (int) cx, y + 4, 0xFFE6C84A);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = this.hovered(mx, my);
        if (button == 0 && i >= 0) {
            this.onPick.accept(i);
            this.onClose();
            return true;
        }
        if (i < 0) {
            this.onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
