package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Item decorations of the Rust screens: the amount, the cooldown and the durability as a thin vertical bar on the left edge
 * of the item (grey track, green fill from the bottom) instead of the vanilla bar under the item.
 */
public final class Dura {
    private static final int TRACK = 0xFF616161;
    private static final int FILL = 0xFF00EF17;

    private Dura() {
    }

    /** x, y = the corner of the 16x16 item, like GuiGraphics.renderItemDecorations */
    public static void decorations(GuiGraphics g, Font font, ItemStack st, int x, int y) {
        if (st.isEmpty()) {
            return;
        }
        g.pose().pushPose();
        if (st.getCount() != 1) {
            String s = String.valueOf(st.getCount());
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.drawString(font, s, x + 19 - 2 - font.width(s), y + 6 + 3, 0xFFFFFF, true);
        }
        if (st.isBarVisible()) {
            float frac = Mth.clamp(st.getBarWidth() / 13.0F, 0.0F, 1.0F);
            int h = Math.max(1, Math.round(16.0F * frac));
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.fill(x, y, x + 1, y + 16, TRACK);
            g.fill(x, y + 16 - h, x + 1, y + 16, FILL);
        }
        Minecraft mc = Minecraft.getInstance();
        float cd = mc.player == null ? 0.0F
                : mc.player.getCooldowns().getCooldownPercent(st.getItem(), mc.getFrameTime());
        if (cd > 0.0F) {
            int top = y + Mth.floor(16.0F * (1.0F - cd));
            g.fill(RenderType.guiOverlay(), x, top, x + 16, top + Mth.ceil(16.0F * cd), Integer.MAX_VALUE);
        }
        g.pose().popPose();
    }
}
