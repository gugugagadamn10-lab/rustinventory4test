package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Loot screen of the large wooden box (same look as the loot screen of the other containers: box on the left, your
 * inventory on the right). Hover loot works both ways: with the hover key held, an item you rest the cursor on goes
 * to the other side - out of the box into your inventory, out of your inventory into the box.
 */
public class BigChestScreen extends Screen {
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int LCOLS = 9;
    private static final int RCOLS = 6;
    private static final int GRID_Y = 42;
    private static final int GAP = 36;
    private static final int PX = LCOLS * CELL + GAP;
    private static final int W = PX + RCOLS * CELL;
    /** how long the cursor has to rest on an item (ms) */
    private static final long DWELL = 350L;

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
    /** {menu index, x, y, belt number (0 none), 1 = your inventory} */
    private final List<int[]> slots = new ArrayList<>();
    private int rows = 1;
    private int h = 200;
    private float scale = 1.0F;
    private int ox;
    private int oy;
    private int hovered = -1;
    private int hoverCx;
    private int hoverCy;
    private long lastClickTime;
    private int lastClickSlot = -1;
    private int dwellSlot = -1;
    private long dwellSince;
    private boolean blurred;

    public BigChestScreen(AbstractContainerMenu menu, Component title) {
        super(title);
        this.menu = menu;
        this.player = Minecraft.getInstance().player;
    }

    @Override
    protected void init() {
        slots.clear();
        int n = 0;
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
            } else {
                slots.add(new int[] {i, (n % LCOLS) * CELL, GRID_Y + (n / LCOLS) * CELL, 0, 0});
                n++;
            }
        }
        rows = Math.max(1, (n + LCOLS - 1) / LCOLS);
        h = Math.max(GRID_Y + rows * CELL + 34, beltY + CELL + 6);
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
        return oy + GRID_Y + rows * CELL + 6;
    }

    private int btnW() {
        return LCOLS * CELL;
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

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        this.renderBackground(g);
        int mx = (int) vx(rawMx);
        int my = (int) vy(rawMy);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0F);

        g.drawString(this.font, this.title, ox, oy + 30, TITLE_COLOR, true);
        g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.inventory", "ИНВЕНТАРЬ"),
                ox + PX, oy + 30, TITLE_COLOR, true);
        g.fill(ox - 3, oy + GRID_Y - 3, ox + LCOLS * CELL + 1, oy + GRID_Y + rows * CELL + 1, PANEL_BG);
        g.fill(ox + PX - 3, oy + GRID_Y - 3, ox + PX + RCOLS * CELL + 1, oy + GRID_Y + 5 * CELL + 1, PANEL_BG);
        int beltY = GRID_Y + 5 * CELL + 10;
        g.fill(ox + PX - 3, oy + beltY - 3, ox + PX + RCOLS * CELL + 1, oy + beltY + CELL + 1, PANEL_BG);

        boolean bo = overButton(mx, my);
        g.fill(btnX(), btnY(), btnX() + btnW(), btnY() + 20, bo ? BTN_HOVER : BTN);
        Component label = Component.translatableWithFallback("gui.rustinventory.loot_all", "ВЗЯТЬ ВСЁ");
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

        hoverLoot(g);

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

    /** hover loot: rest the cursor on an item with the hover key held, a ring fills up, the item moves across */
    private void hoverLoot(GuiGraphics g) {
        boolean active = hovered >= 0 && !menu.getSlot(hovered).getItem().isEmpty() && menu.getCarried().isEmpty()
                && HoverLoot.holding();
        long now = net.minecraft.Util.getMillis();
        if (!active) {
            dwellSlot = -1;
            return;
        }
        if (hovered != dwellSlot) {
            dwellSlot = hovered;
            dwellSince = now;
        }
        float prog = Math.min(1.0F, (now - dwellSince) / (float) DWELL);
        int segs = 24;
        int lit = Math.round(prog * segs);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 200.0F);
        for (int i = 0; i < segs; i++) {
            double a = -Math.PI / 2.0D + i * 2.0D * Math.PI / segs;
            int px = hoverCx + (int) Math.round(Math.cos(a) * 11.0D);
            int py = hoverCy + (int) Math.round(Math.sin(a) * 11.0D);
            g.fill(px - 1, py - 1, px + 1, py + 1, i < lit ? 0xFFFFFFFF : 0x66000000);
        }
        g.pose().popPose();
        if (prog >= 1.0F) {
            moveAcross(hovered);
            dwellSlot = -1;
        }
    }

    private void click(int slot, int button, ClickType type) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, this.player);
        }
    }

    /** the box and your inventory swap sides: the menu's shift-click moves in both directions */
    private void moveAcross(int idx) {
        if (idx >= 0 && !menu.getSlot(idx).getItem().isEmpty()) {
            click(idx, 0, ClickType.QUICK_MOVE);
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

    /** the box opens in this screen instead of the plain chest screen */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onOpening(ScreenEvent.Opening e) {
            if (e.getNewScreen() instanceof ContainerScreen cs
                    && cs.getTitle().getContents() instanceof TranslatableContents tc
                    && (tc.getKey().equals(BuildSystem.CHEST_TITLE_KEY)
                            || tc.getKey().equals(LootBagEntity.TITLE_KEY))) {
                e.setNewScreen(new BigChestScreen(cs.getMenu(), cs.getTitle()));
            }
        }
    }
}
