package com.rustinv;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Rust-style craft menu (Q): categories, icon grid with zoom on hover, recipe info, craft queue. */
public class RustCraftScreen extends Screen {
    private static final int W = 470;
    private static final int H = 282;
    private static final int CAT_X = 0;
    private static final int CAT_Y = 34;
    private static final int CAT_W = 92;
    private static final int CAT_H = 19;
    private static final int GX = 102;
    private static final int GY = 46;
    private static final int CELL = 38;
    private static final int BOX = 36;
    private static final int COLS = 5;
    private static final int PX = 300;
    private static final int PY = 34;
    private static final int PW = 170;
    private static final int QY = 196;
    private static final int QCELL = 26;
    private static final int QCOLS = 11;

    private static final int PANEL = 0x77181818;
    private static final int CELL_BG = 0x66B4B4A0;
    private static final int BLUE = 0xFF2E7DB4;
    private static final int RED = 0xFFC8322A;
    private static final int ORANGE = 0xFFE8742A;
    private static final int GREEN = 0xFF8CC63F;

    private static final String[] CAT_RU = {"Ресурсы", "Оружие", "Амуниция", "Медицина", "Броня", "Инструменты", "Строительство"};

    private final LocalPlayer player;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private long openedAt = 0L;
    private CraftRecipes.Cat cat = CraftRecipes.Cat.RESOURCES;
    private CraftRecipes.Recipe selected;
    private int qty = 1;
    private final float[] anim = new float[16];

    public RustCraftScreen(LocalPlayer player) {
        super(Component.translatableWithFallback("gui.rustinventory.craft.title", "Крафт"));
        this.player = player;
        selectFirst();
    }

    private void selectFirst() {
        List<CraftRecipes.Recipe> l = CraftRecipes.valid(cat);
        selected = l.isEmpty() ? null : l.get(0);
        qty = 1;
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = net.minecraft.Util.getMillis();
            RustFx.blurOn();
        }
        scale = Math.min(1.0F, Math.min(this.width / (W + 20.0F), this.height / (H + 20.0F)));
        ox = (int) ((this.width / scale - W) / 2);
        oy = (int) ((this.height / scale - H) / 2);
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int c, int t) {
        g.fill(x, y, x + w, y + t, c);
        g.fill(x, y + h - t, x + w, y + h, c);
        g.fill(x, y, x + t, y + h, c);
        g.fill(x + w - t, y, x + w, y + h, c);
    }

    private void bigItem(GuiGraphics g, ItemStack st, float cx, float cy, float s) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0F);
        g.pose().scale(s, s, 1.0F);
        g.renderItem(st, -8, -8);
        g.pose().popPose();
    }

    private void text(GuiGraphics g, String s, float x, float y, float sc, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.drawString(this.font, s, 0, 0, color, true);
        g.pose().popPose();
    }

    private void centered(GuiGraphics g, String s, float cx, float y, float sc, int color) {
        text(g, s, cx - this.font.width(s) * sc / 2.0F, y, sc, color);
    }

    private static String name(ItemStack st) {
        return st.getHoverName().getString();
    }

    private int maxQty() {
        return selected == null ? 1 : Mth.clamp(CraftRecipes.maxCraftable(player, selected), 1, CraftRecipes.MAX_QUEUE);
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        float fx = RustFx.fade(openedAt);
        RustFx.tint(g, this.width, this.height, fx);
        int mx = (int) (rawMx / scale);
        int my = (int) (rawMy / scale);

        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0F);

        // top: back to inventory
        int bx = ox + W / 2 - 70;
        boolean overInv = in(mx, my, bx, oy, 140, 22);
        g.fill(bx, oy, bx + 140, oy + 22, overInv ? 0xDD6E6E60 : 0xDD4F4F46);
        centered(g, Component.translatableWithFallback("gui.rustinventory.craft.inventory", "Инвентарь").getString().toUpperCase(),
                bx + 70, oy + 7, 1.0F, 0xFFE6E6D2);

        // categories
        CraftRecipes.Cat[] cats = CraftRecipes.Cat.values();
        for (int i = 0; i < cats.length; i++) {
            int x = ox + CAT_X;
            int y = oy + CAT_Y + i * (CAT_H + 2);
            boolean sel = cats[i] == cat;
            boolean over = in(mx, my, x, y, CAT_W, CAT_H);
            g.fill(x, y, x + CAT_W, y + CAT_H, sel ? BLUE : (over ? 0x99555555 : 0x77222222));
            g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.craft.cat." + cats[i].id, CAT_RU[i]).getString().toUpperCase(),
                    x + 6, y + 6, sel ? 0xFFFFFFFF : 0xFFC8C8C8, true);
            String n = String.valueOf(CraftRecipes.valid(cats[i]).size());
            g.drawString(this.font, n, x + CAT_W - 6 - this.font.width(n), y + 6, sel ? 0xFFFFFFFF : 0xFF8C8C8C, true);
        }

        // grid
        List<CraftRecipes.Recipe> list = CraftRecipes.valid(cat);
        g.fill(ox + GX - 4, oy + GY - 4, ox + GX + COLS * CELL + 2, oy + GY + 3 * CELL + 2, PANEL);
        CraftRecipes.Recipe hover = null;
        for (int k = 0; k < list.size() && k < anim.length; k++) {
            CraftRecipes.Recipe r = list.get(k);
            int x = ox + GX + (k % COLS) * CELL;
            int y = oy + GY + (k / COLS) * CELL;
            boolean over = in(mx, my, x, y, BOX, BOX);
            if (over) {
                hover = r;
            }
            anim[k] += ((over ? 1.0F : 0.0F) - anim[k]) * 0.35F;
            g.fill(x, y, x + BOX, y + BOX, over ? 0x99DCDCC8 : CELL_BG);
            float s = 1.6F * (1.0F + 0.4F * anim[k]);
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 50.0F * anim[k]);
            bigItem(g, r.stack(), x + BOX / 2.0F, y + BOX / 2.0F, s);
            g.pose().popPose();
            if (!CraftRecipes.canCraft(player, r, 1)) {
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 200.0F);
                g.fill(x, y, x + BOX, y + BOX, 0x88000000);
                g.pose().popPose();
            }
            if (r == selected) {
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 210.0F);
                outline(g, x, y, BOX, BOX, RED, 2);
                g.pose().popPose();
            }
        }
        // name tag above the grid
        CraftRecipes.Recipe tagR = hover != null ? hover : selected;
        if (tagR != null) {
            String t = name(tagR.stack()).toUpperCase();
            g.fill(ox + GX - 4, oy + GY - 20, ox + GX + this.font.width(t) + 6, oy + GY - 6, BLUE);
            g.drawString(this.font, t, ox + GX, oy + GY - 16, 0xFFFFFFFF, true);
        }

        drawInfo(g, mx, my);
        drawQueue(g, mx, my);

        g.pose().popPose();
    }

    private void drawInfo(GuiGraphics g, int mx, int my) {
        int px = ox + PX;
        int py = oy + PY;
        g.fill(px, py, px + PW, py + H - PY - 6, PANEL);
        if (selected == null) {
            return;
        }
        ItemStack out = selected.stack();
        g.renderItem(out, px + 6, py + 6);
        centered(g, name(out), px + PW / 2.0F, py + 10, 1.2F, 0xFFFFFFFF);
        String time = "5.0";
        g.drawString(this.font, time, px + PW - 6 - this.font.width(time), py + 6, 0xFFE8C34A, true);
        if (selected.outN() > 1) {
            String c = "x" + selected.outN();
            g.drawString(this.font, c, px + PW - 6 - this.font.width(c), py + 18, 0xFFC8C8C8, true);
        }
        g.fill(px, py + 32, px + PW, py + 33, 0x44FFFFFF);
        bigItem(g, out, px + PW / 2.0F, py + 80, 3.6F);

        int ty = py + 124;
        g.fill(px, ty - 3, px + PW, ty + 11 + 12 * 3 + 2, 0x55000000);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.craft.amount", "Кол-во").getString().toUpperCase(), px + 6, ty, 0xFF9C9C9C, false);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.craft.type", "Предмет").getString().toUpperCase(), px + 40, ty, 0xFF9C9C9C, false);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.craft.total", "Всего").getString().toUpperCase(), px + 104, ty, 0xFF9C9C9C, false);
        String hv = Component.translatableWithFallback("gui.rustinventory.craft.have", "Есть").getString().toUpperCase();
        g.drawString(this.font, hv, px + PW - 6 - this.font.width(hv), ty, 0xFF9C9C9C, false);
        int row = 0;
        for (CraftRecipes.Ing i : selected.ing()) {
            int y = ty + 12 + row * 12;
            int have = CraftRecipes.count(player, i.get());
            int total = i.n() * qty;
            g.drawString(this.font, String.valueOf(i.n()), px + 6, y, 0xFFE8C34A, false);
            g.drawString(this.font, name(new ItemStack(i.get())), px + 40, y, 0xFFE8C34A, false);
            g.drawString(this.font, String.valueOf(total), px + 104, y, 0xFFE8C34A, false);
            String h = String.valueOf(have);
            g.drawString(this.font, h, px + PW - 6 - this.font.width(h), y, have >= total ? 0xFF8CC63F : 0xFFE05A4A, false);
            row++;
        }

        // quantity + craft
        int by = oy + H - 34;
        button(g, px + 6, by, 18, 18, "-", mx, my);
        g.fill(px + 26, by, px + 66, by + 18, 0x99000000);
        centered(g, String.valueOf(qty), px + 46, by + 5, 1.0F, 0xFFFFFFFF);
        button(g, px + 68, by, 18, 18, "+", mx, my);
        button(g, px + 88, by, 18, 18, ">|", mx, my);
        boolean can = CraftRecipes.canCraft(player, selected, qty);
        boolean overCraft = in(mx, my, px + PW - 60, by, 54, 18);
        g.fill(px + PW - 60, by, px + PW - 6, by + 18, can ? (overCraft ? 0xFF9DD64F : GREEN) : 0xFF555555);
        centered(g, Component.translatableWithFallback("gui.rustinventory.craft.craft", "Создать").getString().toUpperCase(), px + PW - 33, by + 5, 1.0F,
                can ? 0xFFFFFFFF : 0xFF999999);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String s, int mx, int my) {
        g.fill(x, y, x + w, y + h, in(mx, my, x, y, w, h) ? 0xFF6E6E60 : 0xFF4F4F46);
        centered(g, s, x + w / 2.0F, y + 5, 1.0F, 0xFFFFFFFF);
    }

    private void drawQueue(GuiGraphics g, int mx, int my) {
        text(g, Component.translatableWithFallback("gui.rustinventory.craft.queue", "Очередь крафта").getString().toUpperCase(), ox + 4, oy + H - 30, 2.0F, 0x33FFFFFF);
        List<CraftRecipes.Recipe> q = ClientCraft.QUEUE;
        for (int i = 0; i < q.size(); i++) {
            int x = ox + (i % QCOLS) * QCELL;
            int y = oy + QY + (i / QCOLS) * QCELL;
            boolean over = in(mx, my, x, y, QCELL - 2, QCELL - 2);
            g.fill(x, y, x + QCELL - 2, y + QCELL - 2, over ? 0x99E8742A : CELL_BG);
            g.renderItem(q.get(i).stack(), x + 4, y + 4);
            if (i == 0) {
                int w = (int) ((QCELL - 2) * (1.0F - ClientCraft.head / (float) CraftRecipes.CRAFT_TICKS));
                g.fill(x, y + QCELL - 4, x + Mth.clamp(w, 0, QCELL - 2), y + QCELL - 2, BLUE);
                String s = String.format("%.1f", ClientCraft.secondsLeft());
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 200.0F);
                g.drawString(this.font, s, x + 2, y + 1, 0xFFFFFFFF, true);
                g.pose().popPose();
            }
            if (over) {
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 250.0F);
                centered(g, "X", x + (QCELL - 2) / 2.0F, y + 2, 2.0F, ORANGE);
                g.pose().popPose();
            }
        }
    }

    @Override
    public boolean mouseClicked(double rawMx, double rawMy, int button) {
        int mx = (int) (rawMx / scale);
        int my = (int) (rawMy / scale);
        if (button != 0) {
            return super.mouseClicked(rawMx, rawMy, button);
        }
        if (in(mx, my, ox + W / 2 - 70, oy, 140, 22)) {
            openInventory();
            return true;
        }
        CraftRecipes.Cat[] cats = CraftRecipes.Cat.values();
        for (int i = 0; i < cats.length; i++) {
            if (in(mx, my, ox + CAT_X, oy + CAT_Y + i * (CAT_H + 2), CAT_W, CAT_H)) {
                cat = cats[i];
                selectFirst();
                return true;
            }
        }
        List<CraftRecipes.Recipe> list = CraftRecipes.valid(cat);
        for (int k = 0; k < list.size(); k++) {
            if (in(mx, my, ox + GX + (k % COLS) * CELL, oy + GY + (k / COLS) * CELL, BOX, BOX)) {
                if (list.get(k) == selected) {
                    craft(); // second click crafts
                } else {
                    selected = list.get(k);
                    qty = 1;
                }
                return true;
            }
        }
        int px = ox + PX;
        int by = oy + H - 34;
        if (selected != null) {
            if (in(mx, my, px + 6, by, 18, 18)) {
                qty = Math.max(1, qty - (hasShiftDown() ? 5 : 1));
                return true;
            }
            if (in(mx, my, px + 68, by, 18, 18)) {
                qty = Math.min(CraftRecipes.MAX_QUEUE, qty + (hasShiftDown() ? 5 : 1));
                return true;
            }
            if (in(mx, my, px + 88, by, 18, 18)) {
                qty = maxQty();
                return true;
            }
            if (in(mx, my, px + PW - 60, by, 54, 18)) {
                craft();
                return true;
            }
        }
        for (int i = 0; i < ClientCraft.QUEUE.size(); i++) {
            if (in(mx, my, ox + (i % QCOLS) * QCELL, oy + QY + (i / QCOLS) * QCELL, QCELL - 2, QCELL - 2)) {
                CraftNet.cancel(i);
                return true;
            }
        }
        return super.mouseClicked(rawMx, rawMy, button);
    }

    private void craft() {
        if (selected != null && CraftRecipes.canCraft(player, selected, 1)) {
            CraftNet.queue(selected.id(), qty);
        }
    }

    private void openInventory() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new InventoryScreen(this.player));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (CraftKeys.KEY.matches(key, scan)) {
            this.onClose();
            return true;
        }
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scan)) {
            openInventory();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        RustFx.blurOff();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
