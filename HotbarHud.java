package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The belt on the screen: 6 flat slots with numbers, the selected one blue (same look as the inventory screen).
 * Replaces the vanilla hotbar overlay.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HotbarHud {
    private static final int SLOTS = 6;
    private static final int SLOT_BG = 0x88484844;
    private static final int SEL_BLUE = 0xCC2F78C8;

    private HotbarHud() {
    }

    @SubscribeEvent
    public static void onPre(RenderGuiOverlayEvent.Pre e) {
        if (e.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) {
            return;
        }
        e.setCanceled(true);
        if (mc.options.hideGui || mc.screen != null) {
            return;
        }
        GuiGraphics g = e.getGuiGraphics();
        double s = mc.getWindow().getGuiScale();
        float W = mc.getWindow().getWidth();
        float H = mc.getWindow().getHeight();
        int slot = Math.round(H * 0.0815F);
        int gap = Math.round(H * 0.0083F);
        int total = SLOTS * slot + (SLOTS - 1) * gap;
        int x0 = Math.round((W - total) / 2.0F);
        int y0 = Math.round(H - H * 0.0296F - slot);
        int sel = mc.player.getInventory().selected;
        g.pose().pushPose();
        g.pose().scale((float) (1.0 / s), (float) (1.0 / s), 1.0F);
        float ts = slot * 0.34F / 8.0F;
        float ks = slot * 0.8F / 16.0F;
        for (int i = 0; i < SLOTS; i++) {
            int x = x0 + i * (slot + gap);
            g.fill(x, y0, x + slot, y0 + slot, i == sel ? SEL_BLUE : SLOT_BG);
            g.pose().pushPose();
            g.pose().translate(x + slot * 0.08F, y0 + slot * 0.06F, 0.0F);
            g.pose().scale(ts, ts, 1.0F);
            g.drawString(mc.font, String.valueOf(i + 1), 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
            ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x + slot / 2.0F, y0 + slot / 2.0F, 100.0F);
                g.pose().scale(ks, ks, 1.0F);
                g.renderItem(st, -8, -8);
                g.renderItemDecorations(mc.font, st, -8, -8);
                g.pose().popPose();
            }
        }
        g.pose().popPose();
    }
}
