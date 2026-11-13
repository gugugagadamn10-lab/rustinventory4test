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
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int RCOLS = 6;
    private static final int GRID_Y = 42;
    private static final int GAP = 36;
    private static final int LW = 5 * CELL;
    private static final int PX = LW + GAP;
    private static final int W = PX + RCOLS * CELL;
    private static final int COL = 2 * CELL;

    // rows of the furnace side (relative to the top of the layout)
    private static final int FUEL_Y = 54;
    private static final int CHAR_Y = FUEL_Y + CELL;
    private static final int ORE_LABEL_Y = CHAR_Y + CELL + 8;
    private static final int ORE_Y = ORE_LABEL_Y + 12;
    private static final int BAR_Y = ORE_Y + BOX + 2;
    private static final int OUT_LABEL_Y = BAR_Y + 10;
    private static final int OUT_Y = OUT_LABEL_Y + 12;
    private static final int BTN_Y = OUT_Y + BOX + 8;
    private static final int H = BTN_Y + 20 + 6;

    private static final int SLOT_BG = 0x66B4B4A0;
    private static final int SLOT_HOVER = 0x99DCDCC8;
    private static final int SLOT_BORDER = 0x55000000;
    private static final int PANEL_BG = 0x66000000;
    private static final int TITLE_COLOR = 0xFFD2D2C4;
    private static final int SELECT_COLOR = 0xFF1E6B2A;
    private static final int LABEL_COLOR = 0xFFA6A694;
    private static final int ON_COLOR = 0xFF7BC043;
    private static final int OFF_COLOR = 0xFFC8553D;
    private static final int BAR_BG = 0x88000000;
    private static final int BAR_FILL = 0xFFE8A33A;

    private final FurnaceMenu menu;
    private final LocalPlayer player;
    /** {menu index, x, y, belt number (0 none), 1 = your inventory} */
    private final List<int[]> slots = new ArrayList<>();
    private int h = H;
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
        // the furnace
        slots.add(new int[] {FurnaceLogic.FUEL, 0, FUEL_Y, 0, 0});
        slots.add(new int[] {FurnaceLogic.CHARCOAL, 0, CHAR_Y, 0, 0});
        for (int i = 0; i < FurnaceLogic.LANES; i++) {
            slots.add(new int[] {FurnaceLogic.ORE + i, i * COL, ORE_Y, 0, 0});
            slots.add(new int[] {FurnaceLogic.OUT + i, i * COL, OUT_Y, 0, 0});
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
        h = Math.max(H, beltY + CELL + 6);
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

    private int btnX() {
        return ox;
    }

    private int btnY() {
        return oy + BTN_Y;
    }

    private int btnW() {
        return LW;
    }

    private boolean overButton(double mx, double my) {
        return mx >= btnX() && mx < btnX() + btnW() && my >= btnY() && my < btnY() + 20;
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

    private void label(GuiGraphics g, String key, String fallback, int x, int y) {
        g.drawString(this.font, Component.translatableWithFallback(key, fallback), x, y, LABEL_COLOR, true);
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        this.renderBackground(g);
        int mx = (int) vx(rawMx);
        int my = (int) vy(rawMy);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0F);

        boolean on = menu.burning();
        g.drawString(this.font, this.title, ox, oy + 30, TITLE_COLOR, true);
        Component state = Component.translatableWithFallback(on ? "gui.rustinventory.furnace.on" : "gui.rustinventory.furnace.off",
                on ? "ВКЛЮЧЕНА" : "ВЫКЛЮЧЕНА");
        g.drawString(this.font, state, ox + LW - this.font.width(state), oy + 30, on ? ON_COLOR : OFF_COLOR, true);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.inventory", "ИНВЕНТАРЬ"),
                ox + PX, oy + 30, TITLE_COLOR, true);

        // panels
        g.fill(ox - 3, oy + GRID_Y - 3, ox + LW + 3, oy + H - 3, PANEL_BG);
        g.fill(ox + PX - 3, oy + GRID_Y - 3, ox + PX + RCOLS * CELL + 1, oy + GRID_Y + 5 * CELL + 1, PANEL_BG);
        int beltY = GRID_Y + 5 * CELL + 10;
        g.fill(ox + PX - 3, oy + beltY - 3, ox + PX + RCOLS * CELL + 1, oy + beltY + CELL + 1, PANEL_BG);

        // captions
        label(g, "gui.rustinventory.furnace.fuel", "Топливо", ox + CELL + 4, oy + FUEL_Y + 7);
        label(g, "gui.rustinventory.furnace.byproduct", "Древесный уголь", ox + CELL + 4, oy + CHAR_Y + 7);
        label(g, "gui.rustinventory.furnace.ore", "РУДА", ox, oy + ORE_LABEL_Y);
        label(g, "gui.rustinventory.furnace.result", "РЕЗУЛЬТАТ", ox, oy + OUT_LABEL_Y);

        // progress bars under the ore slots
        for (int i = 0; i < FurnaceLogic.LANES; i++) {
            int bx = ox + i * COL;
            int by = oy + BAR_Y;
            g.fill(bx, by, bx + BOX, by + 4, BAR_BG);
            if (on && !menu.getSlot(FurnaceLogic.ORE + i).getItem().isEmpty()) {
                int fill = (int) (BOX * menu.progress(i));
                g.fill(bx, by, bx + fill, by + 4, BAR_FILL);
            }
        }

        boolean bo = overButton(mx, my);
        int base = on ? 0xDD7A3A2E : 0xDD3E6B2A;
        int hov = on ? 0xDD9A4A3A : 0xDD4F8A36;
        g.fill(btnX(), btnY(), btnX() + btnW(), btnY() + 20, bo ? hov : base);
        Component bl = Component.translatableWithFallback(on ? "gui.rustinventory.furnace.turn_off" : "gui.rustinventory.furnace.turn_on",
                on ? "ВЫКЛЮЧИТЬ" : "ВКЛЮЧИТЬ");
        g.drawString(this.font, bl, btnX() + (btnW() - this.font.width(bl)) / 2, btnY() + 6, 0xFFFFFFFF, true);

        hovered = -1;
        centers.clear();
        int selected = this.player.getInventory().selected;
        for (int[] s : slots) {
            int x = ox + s[1];
            int y = oy + s[2];
            boolean over = mx >= x && mx < x + BOX && my >= y && my < y + BOX;
            centers.put(s[0], new int[] {x + BOX / 2, y + BOX / 2});
            if (over) {
                hovered = s[0];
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
