package com.rustinv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/** The radial menu of the building plan: a cream ring, the hovered piece turns red, click selects. */
public class BuildWheelScreen extends Screen {
    private static final float R_IN = 62.0F;
    private static final float R_OUT = 112.0F;

    public BuildWheelScreen() {
        super(Component.empty());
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
        int n = BuildPiece.values().length;
        // angle 0 = straight up, clockwise
        double a = Math.toDegrees(Math.atan2(dx, -dy));
        if (a < 0) {
            a += 360.0D;
        }
        double sector = 360.0D / n;
        return (int) ((a + sector / 2.0D) % 360.0D / sector);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, this.width, this.height, 0x70000000);
        int n = BuildPiece.values().length;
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
            float r = h ? 0.80F : 0.96F;
            float gg = h ? 0.22F : 0.90F;
            float b = h ? 0.12F : 0.85F;
            float ro = h ? R_OUT + 8 : R_OUT;
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            int steps = 16;
            for (int s = 0; s <= steps; s++) {
                double a = a0 + (a1 - a0) * s / steps;
                float sx = (float) Math.sin(a);
                float sy = (float) -Math.cos(a);
                bb.vertex(m, cx + sx * R_IN, cy + sy * R_IN, 0).color(r, gg, b, 0.95F).endVertex();
                bb.vertex(m, cx + sx * ro, cy + sy * ro, 0).color(r, gg, b, 0.95F).endVertex();
            }
            BufferUploader.drawWithShader(bb.end());
        }
        RenderSystem.disableBlend();
        // labels on the ring
        for (int i = 0; i < n; i++) {
            BuildPiece p = BuildPiece.byOrdinal(i);
            double a = Math.toRadians(i * sector);
            int lx = (int) (cx + Math.sin(a) * (R_IN + R_OUT) / 2.0D);
            int ly = (int) (cy - Math.cos(a) * (R_IN + R_OUT) / 2.0D);
            int col = i == hov ? 0xFFFFFFFF : 0xFFB02A15;
            String name = Component.translatableWithFallback(p.langKey(), p.fallback()).getString();
            g.drawCenteredString(this.font, name, lx, ly - 4, col);
        }
        // centre: name and cost of the hovered (or current) piece
        BuildPiece cur = hov >= 0 ? BuildPiece.byOrdinal(hov) : BuildLogic.selected(this.minecraft.player.getMainHandItem());
        g.drawCenteredString(this.font, Component.translatableWithFallback(cur.langKey(), cur.fallback()), (int) cx,
                (int) cy - 12, 0xFFFFFFFF);
        boolean ok = BuildLogic.affordable(this.minecraft.player, cur);
        g.drawCenteredString(this.font, Component.translatableWithFallback("build.rustinventory.cost", "Дерево: -%s",
                cur.cost), (int) cx, (int) cy + 4, ok ? 0xFFCCCCCC : 0xFFFF5555);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = this.hovered(mx, my);
        if (button == 0 && i >= 0) {
            BuildSystem.CH.sendToServer(new BuildSystem.Msg(1, i));
            // update the local copy right away, so the preview changes without waiting for the server
            this.minecraft.player.getMainHandItem().getOrCreateTag().putInt("Piece", i);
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
