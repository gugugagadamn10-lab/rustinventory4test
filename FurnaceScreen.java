package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Screen of the furnace, in the style of the loot screens of the mod: the furnace on the left (fuel and its charcoal,
 * three ore slots with progress bars, three result slots, the on / off button), your inventory on the right.
 * Hover loot works like in the large box: with the hover key held, an item you rest the cursor on goes to the other
 * side (ore and fuel from your inventory into the furnace, anything from the furnace into your inventory).
 */
public class FurnaceScreen extends Screen implements MenuAccess<FurnaceMenu> {
    // the furnace (like the old Rust furnace window: a row of 6 slots, then the controls)
    private static final int FCELL = 36;
    private static final int FBOX = 32;
    private static final int PAD = 6;
    private static final int LW = 6 * FCELL + 2 * PAD - 4;
    private static final int HEAD_Y = 28;
    private static final int HEAD_H = 16;
    private static final int CONT_BAR_Y = HEAD_Y + HEAD_H + 4;
    private static final int SLOT_Y = CONT_BAR_Y + 18;
    private static final int BAR_Y = SLOT_Y + FBOX + 3;
    private static final int CTRL_BAR_Y = BAR_Y + 12;
    private static final int BTN_Y = CTRL_BAR_Y + 22;
    private static final int BTN_W = 84;
    private static final int BTN_H = 32;
    private static final int DESC_LINES = 6;
    private static final int FURN_BOTTOM = BTN_Y + Math.max(BTN_H, DESC_LINES * 10) + PAD;

    // your inventory
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int RCOLS = 6;
    private static final int GRID_Y = 42;
    private static final int GAP = 28;
    private static final int PX = LW + GAP;
    private static final int W = PX + RCOLS * CELL;

    private static final int SLOT_BG = 0x66B4B4A0;
    private static final int SLOT_HOVER = 0x99DCDCC8;
    private static final int SLOT_BORDER = 0x55000000;
    private static final int PANEL_BG = 0x77000000;
    private static final int BAR_BG = 0xAA3A3D40;
    private static final int TITLE_COLOR = 0xFFD2D2C4;
    private static final int SELECT_COLOR = 0xFF1E6B2A;
    private static final int TEXT_COLOR = 0xFFC9C9BD;
    private static final int ON_COLOR = 0xFF9ACD4A;
    private static final int OFF_COLOR = 0xFFD9684F;
    private static final int PROG_BG = 0x88000000;
    private static final int PROG_FILL = 0xFFE8A33A;

    private final FurnaceMenu menu;
    private final LocalPlayer player;
    /** {menu index, x, y, belt number (0 none), 1 = your inventory} */
    private final List<int[]> slots = new ArrayList<>();
    private int h = FURN_BOTTOM;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private int hovered = -1;
    private final java.util.Map<Integer, int[]> centers = new java.util.HashMap<>();
    private final HoverLoot hoverLoot = new HoverLoot();
    private long lastClickTime;
    private int lastClickSlot = -1;
    private boolean blurred;

    public FurnaceScreen(FurnaceMenu menu, Inventory inv, Component title) {
        super(title);
        this.menu = menu;
        this.player = Minecraft.getInstance().player;
    }

    @Override
    public FurnaceMenu getMenu() {
        return this.menu;
    }

    @Override
    protected void init() {
        slots.clear();
        // the furnace: fuel, 3 ore, charcoal, free slot - in a row, in the order of the menu
        for (int i = 0; i < FurnaceLogic.SLOTS; i++) {
            slots.add(new int[] {i, PAD + i * FCELL, SLOT_Y, 0, 0});
        }
        // your inventory (the same layout as the loot screen of the large box)
        int beltY = GRID_Y + 5 * CELL + 10;
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.container == this.player.getInventory()) {
                int ci = s.getContainerSlot();
                if (ci >= 9 && ci <= 35) {
                    int k = ci - 9;
                    slots.add(new int[] {i, PX + (k % RCOLS) * CELL, GRID_Y + (k / RCOLS) * CELL, 0, 1});
                } else if (ci >= 6 && ci <= 8) {
                    int k = 27 + (ci - 6);
                    slots.add(new int[] {i, PX + (k % RCOLS) * CELL, GRID_Y + (k / RCOLS) * CELL, 0, 1});
                } else if (ci >= 0 && ci <= 5) {
                    slots.add(new int[] {i, PX + ci * CELL, beltY, ci + 1, 1});
                }
            }
        }
        h = Math.max(FURN_BOTTOM, beltY + CELL + 6);
        scale = Math.min(1.0F, Math.min(this.width / (W + 24.0F), this.height / (h + 24.0F)));
        ox = (int) ((this.width / scale - W) / 2);
        oy = (int) ((this.height / scale - h) / 2);
        if (!blurred) {
            blurred = true;
            fx("On");
        }
    }

    /** the background blur of the other Rust screens, if the mod has it (looked up by name, so this never breaks) */
    private static void fx(String suffix) {
        try {
            Class<?> c = Class.forName("com.rustinv.RustFx");
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && java.lang.reflect.Modifier.isStatic(m.getModifiers())
                        && m.getName().toLowerCase().startsWith("blur") && m.getName().endsWith(suffix)) {
                    m.setAccessible(true);
                    m.invoke(null);
                    return;
                }
            }
        } catch (Throwable t) {
            // no blur then
        }
    }

    @Override
    public void removed() {
        fx("Off");
        super.removed();
    }

    private double vx(double m) {
        return m / scale;
    }

    private double vy(double m) {
        return m / scale;
    }

    private boolean overButton(double mx, double my) {
        int x = ox + PAD;
        int y = oy + BTN_Y;
        return mx >= x && mx < x + BTN_W && my >= y && my < y + BTN_H;
    }

    private int slotAt(double mx, double my) {
        for (int[] s : slots) {
            int x = ox + s[1];
            int y = oy + s[2];
            int sz = s[4] == 0 ? FBOX : BOX;
            if (mx >= x && mx < x + sz && my >= y && my < y + sz) {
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

    /** 1000 -> "x1,000" like the Rust window */
    private static String xCount(int n) {
        String d = Integer.toString(n);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i > 0 && (d.length() - i) % 3 == 0) {
                b.append(',');
            }
            b.append(d.charAt(i));
        }
        return "x" + b;
    }

    /** the power symbol: a ring open at the top and a bar */
    private static void powerIcon(GuiGraphics g, int cx, int cy, int color) {
        int r = 7;
        for (int a = 0; a < 360; a += 6) {
            if (a > 235 && a < 305) {
                continue; // the gap at the top
            }
            double rad = Math.toRadians(a);
            int px = cx + (int) Math.round(Math.sin(rad) * r);
            int py = cy - (int) Math.round(Math.cos(rad) * r);
            g.fill(px, py, px + 2, py + 2, color);
        }
        g.fill(cx - 1, cy - r - 2, cx + 1, cy + 1, color);
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        this.renderBackground(g);
        int mx = (int) vx(rawMx);
        int my = (int) vy(rawMy);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0F);

        boolean on = menu.burning();

        // ---- the furnace window
        g.fill(ox, oy + HEAD_Y, ox + LW, oy + FURN_BOTTOM, PANEL_BG);
        g.fill(ox, oy + HEAD_Y, ox + LW, oy + HEAD_Y + HEAD_H, BAR_BG);
        g.drawString(this.font, this.title.copy().withStyle(net.minecraft.ChatFormatting.BOLD), ox + PAD, oy + HEAD_Y + 4,
                TITLE_COLOR, true);
        Component state = Component.translatableWithFallback(on ? "gui.rustinventory.furnace.on" : "gui.rustinventory.furnace.off",
                on ? "ВКЛЮЧЕНА" : "ВЫКЛЮЧЕНА");
        g.drawString(this.font, state, ox + LW - PAD - this.font.width(state), oy + HEAD_Y + 4, on ? ON_COLOR : OFF_COLOR, true);

        g.fill(ox + 3, oy + CONT_BAR_Y, ox + LW - 3, oy + CONT_BAR_Y + 14, BAR_BG);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.furnace.contents", "Содержимое"),
                ox + PAD, oy + CONT_BAR_Y + 3, TEXT_COLOR, true);
        g.fill(ox + 3, oy + CTRL_BAR_Y, ox + LW - 3, oy + CTRL_BAR_Y + 14, BAR_BG);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.furnace.controls", "Управление"),
                ox + PAD, oy + CTRL_BAR_Y + 3, TEXT_COLOR, true);

        // progress under the three ore slots
        for (int i = 0; i < FurnaceLogic.LANES; i++) {
            int bx = ox + PAD + (FurnaceLogic.ORE + i) * FCELL;
            int by = oy + BAR_Y;
            g.fill(bx, by, bx + FBOX, by + 3, PROG_BG);
            if (on && !menu.getSlot(FurnaceLogic.ORE + i).getItem().isEmpty()) {
                g.fill(bx, by, bx + (int) (FBOX * menu.progress(i)), by + 3, PROG_FILL);
            }
        }

        // the big button and the text next to it
        boolean bo = overButton(mx, my);
        int bx = ox + PAD;
        int by = oy + BTN_Y;
        int base = on ? 0xEE8E3F31 : 0xEE3F7A2C;
        int hov = on ? 0xEEAA5040 : 0xEE50993A;
        g.fill(bx, by, bx + BTN_W, by + BTN_H, bo ? hov : base);
        outline(g, bx, by, BTN_W, BTN_H, 0x66000000);
        powerIcon(g, bx + 15, by + BTN_H / 2, 0xFFF2E6DC);
        Component bl = Component.translatableWithFallback(on ? "gui.rustinventory.furnace.turn_off" : "gui.rustinventory.furnace.turn_on",
                on ? "Выключить" : "Включить");
        g.drawString(this.font, bl, bx + 27, by + (BTN_H - 8) / 2, 0xFFFFFFFF, true);
        Component desc = on
                ? Component.translatableWithFallback("gui.rustinventory.furnace.desc_on",
                        "Печь включена. Она будет жечь топливо, пока оно не кончится или пока её не выключат. Положите внутрь руду, чтобы переплавить её.")
                : Component.translatableWithFallback("gui.rustinventory.furnace.desc_off",
                        "Печь выключена. Положите внутрь топливо и руду, затем включите её. Результат появится в свободном слоте.");
        int ty = by - 1;
        int line = 0;
        for (net.minecraft.util.FormattedCharSequence seq : this.font.split(desc, LW - 2 * PAD - BTN_W - 8)) {
            if (line++ >= DESC_LINES) {
                break;
            }
            g.drawString(this.font, seq, bx + BTN_W + 8, ty, TEXT_COLOR, false);
            ty += 10;
        }

        // ---- your inventory
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.inventory", "ИНВЕНТАРЬ"),
                ox + PX, oy + 30, TITLE_COLOR, true);
        g.fill(ox + PX - 3, oy + GRID_Y - 3, ox + PX + RCOLS * CELL + 1, oy + GRID_Y + 5 * CELL + 1, PANEL_BG);
        int beltY = GRID_Y + 5 * CELL + 10;
        g.fill(ox + PX - 3, oy + beltY - 3, ox + PX + RCOLS * CELL + 1, oy + beltY + CELL + 1, PANEL_BG);

        hovered = -1;
        centers.clear();
        int selected = this.player.getInventory().selected;
        for (int[] s : slots) {
            boolean furn = s[4] == 0;
            int sz = furn ? FBOX : BOX;
            int x = ox + s[1];
            int y = oy + s[2];
            boolean over = mx >= x && mx < x + sz && my >= y && my < y + sz;
            centers.put(s[0], new int[] {x + sz / 2, y + sz / 2});
            if (over) {
                hovered = s[0];
            }
            g.fill(x, y, x + sz, y + sz, over ? SLOT_HOVER : SLOT_BG);
            outline(g, x, y, sz, sz, SLOT_BORDER);
            if (!furn && s[3] > 0 && s[3] - 1 == selected) {
                g.fill(x, y, x + sz, y + sz, over ? 0xEE4A93E0 : 0xCC2F78C8);
                outline(g, x, y, sz, sz, SLOT_BORDER);
            }
            ItemStack st = menu.getSlot(s[0]).getItem();
            if (!st.isEmpty()) {
                if (furn) {
                    g.pose().pushPose();
                    g.pose().translate(x + 2, y + 2, 0.0F);
                    g.pose().scale(1.75F, 1.75F, 1.0F);
                    g.renderItem(st, 0, 0);
                    g.pose().popPose();
                    String cnt = xCount(st.getCount());
                    g.pose().pushPose();
                    g.pose().translate(0.0F, 0.0F, 200.0F);
                    g.drawString(this.font, cnt, x + sz - 2 - this.font.width(cnt), y + sz - 9, 0xFFFFFFFF, true);
                    g.pose().popPose();
                } else {
                    g.renderItem(st, x + 3, y + 3);
                    g.renderItemDecorations(this.font, st, x + 3, y + 3);
                }
            }
            if (!furn && s[3] > 0) {
                g.drawString(this.font, String.valueOf(s[3]), x + 2, y + 2, 0xFFE6E6D2, true);
            }
        }

        boolean hasItem = hovered >= 0 && !menu.getSlot(hovered).getItem().isEmpty();
        hoverLoot.update(hovered, hasItem, menu.getCarried().isEmpty() && HoverLoot.holding(),
                i -> !menu.getSlot(i).getItem().isEmpty(), this::moveAcross);
        hoverLoot.draw(g, centers);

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

    /** the furnace and your inventory swap sides: the menu's shift-click moves in both directions */
    private void moveAcross(int idx) {
        if (idx >= 0 && !menu.getSlot(idx).getItem().isEmpty()) {
            click(idx, 0, ClickType.QUICK_MOVE);
        }
    }

    @Override
    public boolean mouseClicked(double rawMx, double rawMy, int button) {
        double mx = vx(rawMx);
        double my = vy(rawMy);
        if (overButton(mx, my)) {
            if (button == 0 && this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            }
            return true;
        }
        int s = slotAt(mx, my);
        if (s >= 0) {
            long now = System.currentTimeMillis();
            if (button == 1 && menu.getCarried().isEmpty() && !menu.getSlot(s).getItem().isEmpty()) {
                return true; // hold RMB: hover-loot wheel (handled in render)
            }
            boolean dbl = button == 0 && s == lastClickSlot && now - lastClickTime < 250L;
            lastClickTime = now;
            lastClickSlot = s;
            if (hasShiftDown()) {
                click(s, button, ClickType.QUICK_MOVE);
            } else if (dbl && !menu.getCarried().isEmpty()) {
                click(s, button, ClickType.PICKUP_ALL);
            } else {
                click(s, button, ClickType.PICKUP);
            }
            return true;
        }
        boolean outside = mx < ox - 6 || mx > ox + W + 6 || my < oy - 6 || my > oy + h + 6;
        if (outside && !menu.getCarried().isEmpty()) {
            click(-999, button, ClickType.PICKUP);
            return true;
        }
        return super.mouseClicked(rawMx, rawMy, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.minecraft != null) {
            if (this.minecraft.options.keyInventory.matches(key, scan) || DoorKeys.KEY.matches(key, scan)) {
                this.onClose();
                return true;
            }
            if (key == GLFW.GLFW_KEY_H && menu.getCarried().isEmpty()) {
                return true; // hold H: hover-loot wheel (handled in render)
            }
            if (hovered >= 0) {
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
    public boolean isPauseScreen() {
        return false;
    }
}
