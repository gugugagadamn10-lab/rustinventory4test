package com.rustinv;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Death screen like in Rust: "you died", how long you lived (green) and who killed you (red) at the top,
 * the respawn button bottom right. The killer is read from the death message: a player shows his name,
 * anything else (mobs, fall, fire, ...) shows "педальки".
 */
public class RustDeathScreen extends Screen {
    private static final int BG = 0xE81C2414;
    private static final int BAR = 0xFF1A1A18;
    private static final int GREEN_BOX = 0xFF6F7F2A;
    private static final int RED_BOX = 0xFFB03A2A;
    private static final int TITLE = 0xFF6E6E68;
    private static final int BTN = 0xFF2B3016;
    private static final int BTN_HOVER = 0xFF3A4220;
    private static final int BTN_TEXT = 0xFFB4D03C;
    private static final int BAR_H = 36;
    private static final int BAR_B = 54;
    private static final int[] BAG_COLORS = {0xFFB5522F, 0xFF6F7F2A, 0xFF3B7CB8, 0xFFB5522F, 0xFF6F7F2A};
    private static final net.minecraft.resources.ResourceLocation BAG_ICON =
            new net.minecraft.resources.ResourceLocation(RustInventoryMod.MODID, "textures/item/icon_sleeping_bag.png");

    private final String killer;
    private final String alive;
    private int delay = 0;
    private int btnX;
    private int btnY;
    private int btnW;
    private int btnH = 24;

    public RustDeathScreen(Component cause) {
        super(Component.translatable("deathScreen.title"));
        this.killer = killerName(cause);
        Minecraft mc = Minecraft.getInstance();
        int secs = mc.player == null ? 0 : mc.player.tickCount / 20;
        this.alive = secs >= 3600
                ? (secs / 3600) + "ч" + (secs / 60 % 60) + "м" + (secs % 60) + "с"
                : secs >= 60 ? (secs / 60) + "м" + (secs % 60) + "с" : secs + "с";
    }

    /** the name of the player that killed you, else "педальки" */
    private static String killerName(Component cause) {
        if (cause != null && cause.getContents() instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs();
            for (int i = 1; i < args.length; i++) {
                if (args[i] instanceof Component c) {
                    HoverEvent he = c.getStyle().getHoverEvent();
                    if (he != null && he.getAction() == HoverEvent.Action.SHOW_ENTITY) {
                        HoverEvent.EntityTooltipInfo info = he.getValue(HoverEvent.Action.SHOW_ENTITY);
                        if (info != null && info.type == EntityType.PLAYER) {
                            return info.name != null ? info.name.getString() : c.getString();
                        }
                    }
                }
            }
        }
        return "педальки";
    }

    @Override
    protected void init() {
        this.btnW = this.font.width("СЛУЧАЙНОЕ ВОЗРОЖДЕНИЕ") + 30;
        this.btnX = this.width - this.btnW - 20;
        this.btnY = this.height - BAR_B + 15;
    }

    @Override
    public void tick() {
        this.delay++;
    }

    private int bagCount() {
        return Math.min(BagRegistry.MAX, BagClient.list().size());
    }

    private int bagW() {
        int n = Math.max(1, bagCount());
        int avail = this.btnX - 20 - 16;
        return Math.max(60, Math.min(150, (avail - (n - 1) * 6) / n));
    }

    private int bagX(int i) {
        return 16 + i * (bagW() + 6);
    }

    private int bagY() {
        return this.height - BAR_B + 10;
    }

    private int bagAt(double mx, double my) {
        for (int i = 0; i < bagCount(); i++) {
            if (mx >= bagX(i) && mx < bagX(i) + bagW() && my >= bagY() && my < bagY() + 34) {
                return i;
            }
        }
        return -1;
    }

    private void respawn(long bagId) {
        BagNet.CH.sendToServer(new BagNet.ChooseMsg(bagId));
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.respawn();
            this.minecraft.setScreen(null);
        }
    }

    private boolean overBtn(double mx, double my) {
        return mx >= btnX && mx < btnX + btnW && my >= btnY && my < btnY + btnH;
    }

    private void box(GuiGraphics g, String label, String text, int x, int w, int color) {
        g.pose().pushPose();
        g.pose().translate(x, 5.0F, 0.0F);
        g.pose().scale(0.65F, 0.65F, 1.0F);
        g.drawString(this.font, label, 0, 0, 0xFFB0B0A0, false);
        g.pose().popPose();
        g.fill(x, 14, x + w, 32, color);
        g.drawString(this.font, text, x + (w - this.font.width(text)) / 2, 19, 0xFFFFFFFF, true);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, this.width, this.height, BG);
        g.fill(0, 0, this.width, BAR_H, BAR);
        g.fill(0, this.height - BAR_B, this.width, this.height, BAR);

        g.pose().pushPose();
        g.pose().translate(24.0F, 11.0F, 0.0F);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        g.drawString(this.font, "ВЫ УМЕРЛИ", 0, 0, TITLE, false);
        g.pose().popPose();

        // alive time (green) and the killer (red), in the middle
        int aw = Math.max(60, this.font.width(alive) + 16);
        int kw = Math.max(110, this.font.width(killer) + 20);
        int gap = 18;
        int x0 = (this.width - (aw + gap + kw)) / 2;
        box(g, "ЖИЛ", alive, x0, aw, GREEN_BOX);
        g.fill(x0 + aw + 4, 22, x0 + aw + gap - 4, 24, 0xFF808078);
        box(g, "УБИЛ", killer, x0 + aw + gap, kw, RED_BOX);

        boolean ready = delay >= 20;
        boolean over = ready && overBtn(mx, my);
        g.fill(btnX, btnY, btnX + btnW, btnY + btnH, over ? BTN_HOVER : BTN);
        String rnd = Component.translatableWithFallback("gui.rustinventory.respawn.random", "СЛУЧАЙНОЕ ВОЗРОЖДЕНИЕ")
                .getString();
        g.drawString(this.font, rnd, btnX + (btnW - this.font.width(rnd)) / 2, btnY + 8,
                ready ? BTN_TEXT : 0xFF6A7040, true);

        // sleeping bags: respawn on one of them
        java.util.List<BagNet.Entry> bags = BagClient.list();
        for (int i = 0; i < bagCount(); i++) {
            BagNet.Entry b = bags.get(i);
            int sec = BagClient.secondsLeft(b);
            int bx = bagX(i);
            int by = bagY();
            int bw = bagW();
            boolean usable = ready && sec <= 0;
            boolean hov = usable && mx >= bx && mx < bx + bw && my >= by && my < by + 34;
            int col = BAG_COLORS[i % BAG_COLORS.length];
            if (sec > 0) {
                col = 0xFF4A4A44;
            } else if (hov) {
                col = lighter(col);
            }
            g.fill(bx, by, bx + bw, by + 34, col);
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 0.0F);
            g.blit(BAG_ICON, bx + 4, by + 5, 24, 24, 0.0F, 0.0F, 128, 128, 128, 128);
            g.pose().popPose();
            String shown = this.font.plainSubstrByWidth(b.name().toUpperCase(), bw - 38);
            g.drawString(this.font, shown, bx + 32, by + (sec > 0 ? 8 : 13), sec > 0 ? 0xFFA0A098 : 0xFFFFFFFF, true);
            if (sec > 0) {
                g.drawString(this.font, sec + " с", bx + 32, by + 19, 0xFFD8B04A, false);
            }
        }
    }

    private static int lighter(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 30);
        int g = Math.min(255, ((c >> 8) & 255) + 30);
        int b = Math.min(255, (c & 255) + 30);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && delay >= 20) {
            int bi = bagAt(mx, my);
            if (bi >= 0) {
                BagNet.Entry b = BagClient.list().get(bi);
                if (BagClient.secondsLeft(b) <= 0) {
                    respawn(b.id());
                }
                return true;
            }
            if (overBtn(mx, my)) {
                respawn(0L);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** the vanilla death screen is replaced (hardcore keeps the vanilla one) */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onOpening(ScreenEvent.Opening e) {
            if (e.getNewScreen() instanceof DeathScreen ds) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null && mc.level.getLevelData().isHardcore()) {
                    return;
                }
                Component cause = null;
                for (Field f : DeathScreen.class.getDeclaredFields()) {
                    if (f.getType() == Component.class) {
                        try {
                            f.setAccessible(true);
                            Object v = f.get(ds);
                            if (v instanceof Component c && c.getContents() instanceof TranslatableContents tc
                                    && tc.getKey().startsWith("death.")) {
                                cause = c;
                                break;
                            }
                        } catch (ReflectiveOperationException | RuntimeException ex) {
                            // no cause found: "педальки"
                        }
                    }
                }
                e.setNewScreen(new RustDeathScreen(cause));
            }
        }
    }
}
