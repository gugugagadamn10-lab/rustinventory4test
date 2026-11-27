package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/**
 * The belt on the screen: flat slots without numbers, the selected one blue (same look as the inventory screen), the
 * durability as a thin vertical bar. Drawn by {@link RustHud} (survival / adventure only; creative keeps the vanilla one).
 */
public final class HotbarHud {
    private static final int SLOT_BG = 0x88484844;
    private static final int SEL_BLUE = 0xCC2F78C8;

    private HotbarHud() {
    }

    /** window-pixel layout like the inventory screen; one extra slot is shown when a hotbar slot after the belt is selected */
    public static void draw(GuiGraphics g, Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        int belt = Math.max(1, Math.min(6, ClientConfig.BELT_SIZE.get()));
        int sel = mc.player.getInventory().selected;
        int n = sel >= belt ? belt + 1 : belt;
        double s = mc.getWindow().getGuiScale();
        float W = mc.getWindow().getWidth();
        float H = mc.getWindow().getHeight();
        int slot = Math.round(H * 0.0815F);
        int gap = Math.round(H * 0.0083F);
        int total = n * slot + (n - 1) * gap;
        int x0 = Math.round((W - total) / 2.0F);
        int y0 = Math.round(H - H * 0.0296F - slot);
        g.pose().pushPose();
        g.pose().scale((float) (1.0 / s), (float) (1.0 / s), 1.0F);
        float ks = slot * 0.8F / 16.0F;
        for (int i = 0; i < n; i++) {
            int x = x0 + i * (slot + gap);
            int idx = i < belt ? i : sel;
            g.fill(x, y0, x + slot, y0 + slot, idx == sel ? SEL_BLUE : SLOT_BG);
            ItemStack st = mc.player.getInventory().getItem(idx);
            if (!st.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x + slot / 2.0F, y0 + slot / 2.0F, 100.0F);
                g.pose().scale(ks, ks, 1.0F);
                g.renderItem(st, -8, -8);
                Dura.decorations(g, mc.font, st, -8, -8);
                g.pose().popPose();
            }
        }
        g.pose().popPose();
    }
}
