package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Red "radiation poisoning" banner above the health / food / water bars (bottom right). */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RadHud {
    private static final ResourceLocation ICON = new ResourceLocation(RustInventoryMod.MODID,
            "textures/gui/dmg_radiation.png");

    private RadHud() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("radiation", (gui, g, partial, sw, sh) -> {
            int level = RadNet.clientLevel();
            Minecraft mc = Minecraft.getInstance();
            if (level <= 0 || mc.player == null || mc.options.hideGui) {
                return;
            }
            // drawn in real window pixels so it sits like the other bars at any GUI scale
            double s = mc.getWindow().getGuiScale();
            float W = mc.getWindow().getWidth();
            float H = mc.getWindow().getHeight();
            float x = W * 0.797F;
            float w = W * 0.186F;
            float h = H * 0.0444F;
            float y = H * 0.751F;
            g.pose().pushPose();
            g.pose().scale((float) (1.0 / s), (float) (1.0 / s), 1.0F);
            int x0 = Math.round(x);
            int y0 = Math.round(y);
            int x1 = Math.round(x + w);
            int y1 = Math.round(y + h);
            int numW = Math.round(h * 1.15F);
            g.fill(x0, y0, x1, y1, 0xFFB5372B);
            g.fill(x1 - numW, y0, x1, y1, 0xFF8E2A22);
            int ic = Math.round(h * 0.78F);
            g.blit(ICON, x0 + Math.round(h * 0.2F), y0 + (y1 - y0 - ic) / 2, ic, ic, 0.0F, 0.0F, 20, 20, 20, 20);
            float ts = h * 0.5F / 8.0F;
            String title = Component.translatableWithFallback("hud.rustinventory.radiation",
                    "Радиационное отравление").getString().toUpperCase();
            String num = String.valueOf(level);
            g.pose().pushPose();
            g.pose().translate(x0 + h * 1.2F, y0 + (h - 8 * ts) / 2.0F + ts, 0.0F);
            g.pose().scale(ts, ts, 1.0F);
            g.drawString(mc.font, title, 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
            g.pose().pushPose();
            g.pose().translate(x1 - numW / 2.0F - mc.font.width(num) * ts * 0.6F, y0 + (h - 8 * ts * 1.2F) / 2.0F
                    + ts, 0.0F);
            g.pose().scale(ts * 1.2F, ts * 1.2F, 1.0F);
            g.drawString(mc.font, num, 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
            g.pose().popPose();
        });
    }
}
