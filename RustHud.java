package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Rust-style HUD: status bars bottom right + belt bottom centre. Survival/adventure only. */
public class RustHud {
    private static final int BAR_W = 90;
    private static final int BAR_H = 12;
    private static final int BAR_GAP = 4;
    private static final int SLOT = 22;
    private static final int SLOT_GAP = 2;
    private static final int SLOT_BG = 0x88000000;
    private static final int SLOT_BORDER = 0x66B4B4A0;
    private static final int SELECT_COLOR = 0xFF1E6B2A; // dark green, same as the inventory

    /** True when the vanilla HUD should be replaced (not creative, not spectator). */
    static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.gameMode != null && mc.gameMode.canHurtPlayer() && !mc.player.isSpectator();
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    private static void bar(GuiGraphics g, Font font, int x, int y, float value, float max, int color, String text) {
        g.fill(x, y, x + BAR_W, y + BAR_H, 0x99000000);
        int fw = (int) ((BAR_W - 2) * Mth.clamp(value / Math.max(max, 1.0F), 0.0F, 1.0F));
        g.fill(x + 1, y + 1, x + 1 + fw, y + BAR_H - 1, color);
        g.drawString(font, text, x + BAR_W - 4 - font.width(text), y + 2, 0xFFFFFFFF, true);
    }

    private static void slot(GuiGraphics g, Font font, ItemStack st, int x, int y, boolean sel, String num) {
        g.fill(x, y, x + SLOT, y + SLOT, SLOT_BG);
        outline(g, x, y, SLOT, SLOT, SLOT_BORDER);
        if (sel) {
            outline(g, x, y, SLOT, SLOT, SELECT_COLOR);
            outline(g, x + 1, y + 1, SLOT - 2, SLOT - 2, SELECT_COLOR);
        }
        if (!st.isEmpty()) {
            g.renderItem(st, x + 3, y + 3);
            g.renderItemDecorations(font, st, x + 3, y + 3);
        }
        if (num != null) {
            g.drawString(font, num, x + 2, y + 2, 0xFFE6E6D2, true);
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        try {
            render0(g, w, h);
        } catch (RuntimeException ignored) {
        }
    }

    private static void render0(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || mc.options.hideGui) {
            return;
        }
        LocalPlayer p = mc.player;
        Font font = mc.font;

        // status bars, bottom right
        int bx = w - BAR_W - 8;
        int by = h - 8 - 3 * BAR_H - 2 * BAR_GAP;
        bar(g, font, bx, by, p.getHealth(), p.getMaxHealth(), 0xFF7BA32A, String.valueOf((int) Math.ceil(p.getHealth())));
        bar(g, font, bx, by + BAR_H + BAR_GAP, p.getFoodData().getFoodLevel(), 20.0F, 0xFFE08A1E,
                String.valueOf(p.getFoodData().getFoodLevel()));
        bar(g, font, bx, by + 2 * (BAR_H + BAR_GAP), SegmentArmor.average(p), 20.0F, 0xFF3F8CCB,
                String.valueOf(Math.round(SegmentArmor.average(p))));

        // while a Rust screen is open the belt is shown inside it, so hide this one
        if (mc.screen instanceof RustInventoryScreen || mc.screen instanceof RustLootScreen) {
            return;
        }

        if (mc.screen instanceof RustInventoryScreen || mc.screen instanceof RustLootScreen) {
            return; // the belt is part of the open inventory, no second copy
        }
        // belt: hotbar slots 1-6 (+ one extra box when slots 7-9 are selected)
        int selected = p.getInventory().selected;
        int belt = Math.min(6, ClientConfig.BELT_SIZE.get());
        int n = selected >= belt ? belt + 1 : belt;
        int total = n * SLOT + (n - 1) * SLOT_GAP;
        int x0 = (w - total) / 2;
        int y0 = h - SLOT - 8;
        for (int i = 0; i < belt; i++) {
            slot(g, font, p.getInventory().getItem(i), x0 + i * (SLOT + SLOT_GAP), y0, i == selected, String.valueOf(i + 1));
        }
        if (n == 7) {
            slot(g, font, p.getInventory().getItem(selected), x0 + belt * (SLOT + SLOT_GAP), y0, true, String.valueOf(selected + 1));
        }
    }

    /** Registers the overlay (mod bus). */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Register {
        @SubscribeEvent
        public static void onRegister(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("rust_hud", RustHud::render);
        }
    }

    /** Hides the vanilla hotbar/health/food/armor/xp (forge bus). */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class Hide {
        @SubscribeEvent
        public static void onPre(RenderGuiOverlayEvent.Pre event) {
            if (!active()) {
                return;
            }
            Object o = event.getOverlay();
            if (o == VanillaGuiOverlay.HOTBAR.type()
                    || o == VanillaGuiOverlay.PLAYER_HEALTH.type()
                    || o == VanillaGuiOverlay.FOOD_LEVEL.type()
                    || o == VanillaGuiOverlay.ARMOR_LEVEL.type()
                    || o == VanillaGuiOverlay.EXPERIENCE_BAR.type()) {
                event.setCanceled(true);
            }
        }
    }
}
