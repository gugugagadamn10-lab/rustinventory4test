package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Rust-style loot screen for the Corpse mod menu (left: corpse items, right: your inventory).
 * Works on any container menu: slots that belong to the player inventory go to the right,
 * all other slots go to the left.
 */
public class RustLootScreen extends Screen {
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int COLS = 6;
    private static final int GRID_Y = 42;
    private static final int GAP = 36;
    private static final int PX = COLS * CELL + GAP;
    private static final int W = PX + COLS * CELL;

    private static final int SLOT_BG = 0x66B4B4A0;
    private static final int SLOT_HOVER = 0x99DCDCC8;
    private static final int SLOT_BORDER = 0x55000000;
    private static final int PANEL_BG = 0x66000000;
    private static final int TITLE_COLOR = 0xFFD2D2C4;
    private static final int SELECT_COLOR = 0xFF1E6B2A;
    private static final int BTN = 0xDD4F4F46;
    private static final int BTN_HOVER = 0xDD6E6E60;

    private final AbstractContainerMenu menu;
    private final LocalPlayer player;
    private final List<int[]> slots = new ArrayList<>(); // {menuIndex, relX, relY, belt number (0 none), isPlayer}
    private int corpseRows = 1;
    private int h = 200;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private long openedAt = 0L;
    private int hovered = -1;
    private int hoverCx;
    private int hoverCy;
    private long lastClickTime;
    private int lastClickSlot = -1;
    private final HoverLoot hoverLoot = new HoverLoot();

    public RustLootScreen(AbstractContainerMenu menu, Component title) {
        super(title);
        this.menu = menu;
        this.player = net.minecraft.client.Minecraft.getInstance().player;
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = net.minecraft.Util.getMillis();
            RustFx.blurOn();
        }
        slots.clear();
        int corpseCount = 0;
        int beltY = GRID_Y + 5 * CELL + 10;
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.container == this.player.getInventory()) {
                int ci = s.getContainerSlot();
                if (ci >= 9 && ci <= 35) {
                    int k = ci - 9;
                    slots.add(new int[] {i, PX + (k % COLS) * CELL, GRID_Y + (k / COLS) * CELL, 0, 1});
                } else if (ci >= 6 && ci <= 8) {
                    int k = 27 + (ci - 6);
                    slots.add(new int[] {i, PX + (k % COLS) * CELL, GRID_Y + (k / COLS) * CELL, 0, 1});
                } else if (ci >= 0 && ci <= 5) {
                    slots.add(new int[] {i, PX + ci * CELL, beltY, ci + 1, 1});
                }
            } else {
                slots.add(new int[] {i, (corpseCount % COLS) * CELL, GRID_Y + (corpseCount / COLS) * CELL, 0, 0});
                corpseCount++;
            }
        }
        corpseRows = Math.max(1, (corpseCount + COLS - 1) / COLS);
        h = Math.max(GRID_Y + corpseRows * CELL + 34, beltY + CELL + 6);
        scale = Math.min(1.0F, Math.min(this.width / (W + 24.0F), this.height / (h + 24.0F)));
        ox = (int) ((this.width / scale - W) / 2);
        oy = (int) ((this.height / scale - h) / 2);
    }

    private double vx(double m) { return m / scale; }
    private double vy(double m) { return m / scale; }

    private int btnX() { return ox; }
    private int btnY() { return oy + GRID_Y + corpseRows * CELL + 6; }
    private int btnW() { return COLS * CELL; }
    private int btnH() { return 20; }

    private boolean overButton(double mx, double my) {
        return mx >= btnX() && mx < btnX() + btnW() && my >= btnY() && my < btnY() + btnH();
    }

    private int slotAt(double mx, double my) {
        for (int[] s : slots) {
            int x = ox + s[1];
            int y = oy + s[2];
            if (mx >= x && mx < x + BOX && my >= y && my < y + BOX) {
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

    private boolean isPlayerSlot(int idx) {
        return menu.getSlot(idx).container == this.player.getInventory();
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        float fx = RustFx.fade(openedAt);
        RustFx.tint(g, this.width, this.height, fx);
        int mx = (int) vx(rawMx);
        int my = (int) vy(rawMy);
        g.pose().pushPose();
        float pop = 0.96F + 0.04F * fx;
        g.pose().translate(this.width / 2.0F, this.height / 2.0F, 0.0F);
        g.pose().scale(pop, pop, 1.0F);
        g.pose().translate(-this.width / 2.0F, -this.height / 2.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        g.drawString(this.font, this.title, ox, oy + 30, TITLE_COLOR, true);
        g.drawString(this.font, Component.translatable("gui.rustinventory.inventory"), ox + PX, oy + 30, TITLE_COLOR, true);
        g.fill(ox - 3, oy + GRID_Y - 3, ox + COLS * CELL + 1, oy + GRID_Y + corpseRows * CELL + 1, PANEL_BG);
        g.fill(ox + PX - 3, oy + GRID_Y - 3, ox + PX + COLS * CELL + 1, oy + GRID_Y + 5 * CELL + 1, PANEL_BG);
        int beltY = GRID_Y + 5 * CELL + 10;
        g.fill(ox + PX - 3, oy + beltY - 3, ox + PX + COLS * CELL + 1, oy + beltY + CELL + 1, PANEL_BG);

        // LOOT ALL button
        boolean bo = overButton(mx, my);
        g.fill(btnX(), btnY(), btnX() + btnW(), btnY() + btnH(), bo ? BTN_HOVER : BTN);
        Component label = Component.translatable("gui.rustinventory.loot_all");
        g.drawString(this.font, label, btnX() + (btnW() - this.font.width(label)) / 2, btnY() + 6, 0xFFFFFFFF, true);

        hovered = -1;
        int selected = this.player.getInventory().selected;
        for (int[] s : slots) {
            int x = ox + s[1];
            int y = oy + s[2];
            boolean over = mx >= x && mx < x + BOX && my >= y && my < y + BOX;
            if (over) {
                hovered = s[0];
                hoverCx = x + BOX / 2;
                hoverCy = y + BOX / 2;
            }
            g.fill(x, y, x + BOX, y + BOX, over ? SLOT_HOVER : SLOT_BG);
            outline(g, x, y, BOX, BOX, SLOT_BORDER);
            if (s[4] == 1 && s[3] > 0 && s[3] - 1 == selected) {
                outline(g, x, y, BOX, BOX, SELECT_COLOR);
                outline(g, x + 1, y + 1, BOX - 2, BOX - 2, SELECT_COLOR);
            }
            ItemStack st = menu.getSlot(s[0]).getItem();
            if (!st.isEmpty()) {
                g.renderItem(st, x + 3, y + 3);
                g.renderItemDecorations(this.font, st, x + 3, y + 3);
            }
            if (s[3] > 0) {
                g.drawString(this.font, String.valueOf(s[3]), x + 2, y + 2, 0xFFE6E6D2, true);
            }
        }

        boolean hasItem = hovered >= 0 && !menu.getSlot(hovered).getItem().isEmpty();
        if (hoverLoot.tick(hovered, hasItem, menu.getCarried().isEmpty() && HoverLoot.holding())) {
            quickMove(hovered);
        }
        hoverLoot.draw(g, hoverCx, hoverCy);

        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 232.0F);
            g.renderItem(carried, mx - 8, my - 8);
            g.renderItemDecorations(this.font, carried, mx - 8, my - 8);
            g.pose().popPose();
        }
        g.pose().popPose();

        if (carried.isEmpty() && hovered >= 0) {
            ItemStack hs = menu.getSlot(hovered).getItem();
            if (!hs.isEmpty()) {
                g.renderTooltip(this.font, hs, rawMx, rawMy);
            }
        }
    }

    private void click(int slot, int button, ClickType type) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, this.player);
        }
    }

    /** Corpse slot -> your inventory; your storage slot -> first free belt slot. */
    private void quickMove(int idx) {
        if (idx < 0 || menu.getSlot(idx).getItem().isEmpty()) {
            return;
        }
        if (!isPlayerSlot(idx)) {
            click(idx, 0, ClickType.QUICK_MOVE);
            return;
        }
        int ci = menu.getSlot(idx).getContainerSlot();
        if (ci >= 0 && ci <= 5) {
            return; // already on the belt
        }
        for (int i = 0; i < 6; i++) {
            if (this.player.getInventory().getItem(i).isEmpty()) {
                click(idx, i, ClickType.SWAP);
                return;
            }
        }
    }

    private void lootAll() {
        for (int[] s : slots) {
            if (s[4] == 0 && !menu.getSlot(s[0]).getItem().isEmpty()) {
                click(s[0], 0, ClickType.QUICK_MOVE);
            }
        }
    }

    @Override
    public boolean mouseClicked(double rawMx, double rawMy, int button) {
        double mx = vx(rawMx);
        double my = vy(rawMy);
        if (overButton(mx, my)) {
            if (button == 0) {
                lootAll();
            }
            return true;
        }
        int s = slotAt(mx, my);
        if (s >= 0) {
            long now = System.currentTimeMillis();
            boolean dbl = button == 0 && s == lastClickSlot && now - lastClickTime < 250L;
            lastClickTime = now;
            lastClickSlot = s;
            if (hasShiftDown()) {
                click(s, button, ClickType.QUICK_MOVE);
            } else if (button == 1 && menu.getCarried().isEmpty()) {
                // hold RMB: hover-loot wheel (handled in render)
            } else if (dbl && !menu.getCarried().isEmpty()) {
                click(s, button, ClickType.PICKUP_ALL);
            } else {
                click(s, button, ClickType.PICKUP);
            }
            return true;
        }
        boolean outside = mx < ox - 6 || mx > ox + W + 6 || my < oy - 6 || my > oy + h + 6;
        if (!menu.getCarried().isEmpty()) {
            // any click outside the slots (LMB or RMB) throws the whole carried stack out
            click(-999, 0, ClickType.PICKUP);
            return true;
        }
        return super.mouseClicked(rawMx, rawMy, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.minecraft != null) {
            if (this.minecraft.options.keyInventory.matches(key, scan)) {
                this.onClose();
                return true;
            }
            if (hovered >= 0) {
                if (key == GLFW.GLFW_KEY_H && menu.getCarried().isEmpty()) {
                    return true;
                }
                for (int i = 0; i < 9; i++) {
                    if (this.minecraft.options.keyHotbarSlots[i].matches(key, scan)) {
                        click(hovered, i, ClickType.SWAP);
                        return true;
                    }
                }
                if (this.minecraft.options.keyDrop.matches(key, scan)) {
                    click(hovered, hasControlDown() ? 1 : 0, ClickType.THROW);
                    return true;
                }
            }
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
