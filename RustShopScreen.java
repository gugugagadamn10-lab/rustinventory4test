package com.rustinv;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Rust-style shop (FOR SALE | COST) replacing the CustomNPCs trader GUI.
 * Works through the original container menu: clicking a row clicks the original sold-item slot,
 * so the server side of CustomNPCs handles the purchase. No compile dependency on CustomNPCs.
 */
public class RustShopScreen extends Screen {
    private static final int ROW_H = 30;
    private static final int SHOP_W = 250;
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int COLS = 6;
    private static final int GAP = 30;
    private static final int PX = SHOP_W + GAP;
    private static final int W = PX + COLS * CELL;
    private static final int TOP = 44;

    private static final int PANEL = 0xCC2B3012;
    private static final int ROW_BG = 0x88000000;
    private static final int ROW_HOVER = 0xAA3E4A1A;
    private static final int LIME = 0xFF8CD326;
    private static final int TITLE_COLOR = 0xFFD2D2C4;
    private static final int SLOT_BG = 0x66B4B4A0;
    private static final int SLOT_HOVER = 0x99DCDCC8;
    private static final int SLOT_BORDER = 0x55000000;

    private final AbstractContainerMenu menu;
    private final LocalPlayer player;
    private final List<int[]> rows = new ArrayList<>(); // {menuIdx, sold container index}
    private final List<int[]> pslots = new ArrayList<>(); // {menuIdx, x, y, belt}
    private Container currency;
    private int soldSize = 18;
    private int h = 200;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private long openedAt = 0L;

    public RustShopScreen(AbstractContainerMenu menu, Component title) {
        super(title);
        this.menu = menu;
        this.player = Minecraft.getInstance().player;
        try {
            Object role = field(menu, "role");
            Object cur = role == null ? null : field(role, "inventoryCurrency");
            if (cur instanceof Container c) {
                currency = c;
            }
            Object sold = role == null ? null : field(role, "inventorySold");
            if (sold instanceof Container c) {
                soldSize = c.getContainerSize();
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = net.minecraft.Util.getMillis();
            RustFx.blurOn();
        }
        rows.clear();
        pslots.clear();
        int beltY = TOP + 5 * CELL + 10;
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.container == this.player.getInventory()) {
                int ci = s.getContainerSlot();
                if (ci >= 9 && ci <= 35) {
                    int k = ci - 9;
                    pslots.add(new int[] {i, PX + (k % COLS) * CELL, TOP + (k / COLS) * CELL, 0});
                } else if (ci >= 6 && ci <= 8) {
                    int k = 27 + (ci - 6);
                    pslots.add(new int[] {i, PX + (k % COLS) * CELL, TOP + (k / COLS) * CELL, 0});
                } else if (ci >= 0 && ci <= 5) {
                    pslots.add(new int[] {i, PX + ci * CELL, beltY, ci + 1});
                }
            } else {
                rows.add(new int[] {i, s.getContainerSlot()});
            }
        }
        h = Math.max(TOP + rows.size() * ROW_H + 14, beltY + CELL + 8);
        scale = Math.min(1.0F, Math.min(this.width / (W + 24.0F), this.height / (h + 24.0F)));
        ox = (int) ((this.width / scale - W) / 2);
        oy = (int) ((this.height / scale - h) / 2);
    }

    private ItemStack cur(int soldIdx, int which) {
        if (currency == null) {
            return ItemStack.EMPTY;
        }
        int i = soldIdx + which * soldSize;
        return i < currency.getContainerSize() ? currency.getItem(i) : ItemStack.EMPTY;
    }

    private int owned(ItemStack want) {
        int n = 0;
        for (ItemStack s : this.player.getInventory().items) {
            if (ItemStack.isSameItemSameTags(s, want)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private int rowAt(double mx, double my) {
        for (int r = 0; r < rows.size(); r++) {
            int y = oy + TOP + r * ROW_H;
            if (mx >= ox && mx < ox + SHOP_W && my >= y && my < y + ROW_H - 2) {
                return r;
            }
        }
        return -1;
    }

    private int slotAt(double mx, double my) {
        for (int[] s : pslots) {
            if (mx >= ox + s[1] && mx < ox + s[1] + BOX && my >= oy + s[2] && my < oy + s[2] + BOX) {
                return s[0];
            }
        }
        return -1;
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int hh, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + hh - 1, x + w, y + hh, c);
        g.fill(x, y, x + 1, y + hh, c);
        g.fill(x + w - 1, y, x + w, y + hh, c);
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        float fx = RustFx.fade(openedAt);
        RustFx.tint(g, this.width, this.height, fx);
        int mx = (int) (rawMx / scale);
        int my = (int) (rawMy / scale);
        g.pose().pushPose();
        float pop = 0.96F + 0.04F * fx;
        g.pose().translate(this.width / 2.0F, this.height / 2.0F, 0.0F);
        g.pose().scale(pop, pop, 1.0F);
        g.pose().translate(-this.width / 2.0F, -this.height / 2.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        g.drawString(this.font, this.title.getString().toUpperCase(), ox, oy + 12, TITLE_COLOR, true);
        g.fill(ox - 3, oy + TOP - 22, ox + SHOP_W + 3, oy + TOP + rows.size() * ROW_H + 3, PANEL);
        g.drawString(this.font, Component.translatable("gui.rustinventory.for_sale"), ox + 6, oy + TOP - 15, TITLE_COLOR, true);
        Component cost = Component.translatable("gui.rustinventory.cost");
        g.drawString(this.font, cost, ox + SHOP_W - 80, oy + TOP - 15, TITLE_COLOR, true);

        int hoverRow = rowAt(mx, my);
        ItemStack tip = ItemStack.EMPTY;
        for (int r = 0; r < rows.size(); r++) {
            int[] row = rows.get(r);
            int y = oy + TOP + r * ROW_H;
            ItemStack sold = menu.getSlot(row[0]).getItem();
            g.fill(ox, y, ox + SHOP_W, y + ROW_H - 2, r == hoverRow ? ROW_HOVER : ROW_BG);
            if (r == hoverRow) {
                outline(g, ox, y, SHOP_W, ROW_H - 2, LIME);
            }
            if (sold.isEmpty()) {
                continue;
            }
            g.fill(ox + 4, y + 3, ox + 4 + 22, y + 3 + 22, SLOT_BG);
            g.renderItem(sold, ox + 7, y + 6);
            g.renderItemDecorations(this.font, sold, ox + 7, y + 6);
            String name = this.font.plainSubstrByWidth(sold.getHoverName().getString(), SHOP_W - 120);
            g.drawString(this.font, name, ox + 32, y + 6, 0xFFEDEDDC, true);
            g.drawString(this.font, "x" + sold.getCount(), ox + 32, y + 17, 0xFFA8A890, true);
            if (r == hoverRow && mx >= ox + 4 && mx < ox + 26) {
                tip = sold;
            }
            int cx = ox + SHOP_W - 8;
            boolean free = true;
            for (int k = 1; k >= 0; k--) {
                ItemStack c = cur(row[1], k);
                if (c.isEmpty()) {
                    continue;
                }
                free = false;
                boolean ok = owned(c) >= c.getCount();
                String txt = "x" + c.getCount();
                int tw = this.font.width(txt);
                cx -= tw;
                g.drawString(this.font, txt, cx, y + 11, ok ? 0xFFE6E6D2 : 0xFFE05A4A, true);
                cx -= 18;
                g.renderItem(c, cx, y + 6);
                if (r == hoverRow && mx >= cx && mx < cx + 16) {
                    tip = c;
                }
                cx -= 6;
            }
            if (free) {
                g.drawString(this.font, Component.translatable("gui.rustinventory.free"), cx - 30, y + 11, LIME, true);
            }
        }

        g.drawString(this.font, Component.translatable("gui.rustinventory.inventory"), ox + PX, oy + TOP - 15, TITLE_COLOR, true);
        int beltY = TOP + 5 * CELL + 10;
        g.fill(ox + PX - 3, oy + TOP - 3, ox + PX + COLS * CELL + 1, oy + TOP + 5 * CELL + 1, 0x66000000);
        g.fill(ox + PX - 3, oy + beltY - 3, ox + PX + COLS * CELL + 1, oy + beltY + CELL + 1, 0x66000000);
        int hs = slotAt(mx, my);
        for (int[] s : pslots) {
            int x = ox + s[1];
            int y = oy + s[2];
            g.fill(x, y, x + BOX, y + BOX, s[0] == hs ? SLOT_HOVER : SLOT_BG);
            outline(g, x, y, BOX, BOX, SLOT_BORDER);
            ItemStack st = menu.getSlot(s[0]).getItem();
            if (!st.isEmpty()) {
                g.renderItem(st, x + 3, y + 3);
                g.renderItemDecorations(this.font, st, x + 3, y + 3);
            }
            if (s[3] > 0) {
                g.drawString(this.font, String.valueOf(s[3]), x + 2, y + 2, 0xFFE6E6D2, true);
            }
        }
        g.pose().popPose();

        if (hs >= 0 && !menu.getSlot(hs).getItem().isEmpty()) {
            tip = menu.getSlot(hs).getItem();
        }
        if (!tip.isEmpty()) {
            g.renderTooltip(this.font, tip, rawMx, rawMy);
        }
    }

    private void click(int slot, int button, ClickType type) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, this.player);
        }
    }

    @Override
    public boolean mouseClicked(double rawMx, double rawMy, int button) {
        double mx = rawMx / scale;
        double my = rawMy / scale;
        int r = rowAt(mx, my);
        if (r >= 0 && button == 0) {
            click(rows.get(r)[0], 0, ClickType.PICKUP); // original CustomNPCs buy click
            return true;
        }
        int s = slotAt(mx, my);
        if (s >= 0) {
            click(s, button, hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
            return true;
        }
        if (!menu.getCarried().isEmpty()) {
            click(-999, 0, ClickType.PICKUP);
            return true;
        }
        return super.mouseClicked(rawMx, rawMy, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scan)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        this.player.closeContainer();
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
