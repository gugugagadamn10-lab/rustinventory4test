package com.rustinv;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Rust-style inventory (layout like the Rust screenshot).
 * Talks to the normal player inventory menu (container id 0): server logic stays vanilla.
 *
 * InventoryMenu slot indices: 0 result, 1-4 crafting grid, 5-8 armor (head..feet),
 * 9-35 main inventory, 36-44 hotbar, 45 offhand.
 *
 * Layout: belt = hotbar 1-6 (6 slots). Grid = 6 columns x 5 rows = main inventory (27)
 * + hotbar 7-9 (3), so every vanilla slot is still reachable.
 */
public class RustInventoryScreen extends Screen {
    private static final int CELL = 24;
    private static final int BOX = 22;
    private static final int COLS = 6;
    private static final int ROWS = 5;

    private static final int LEFT_W = 8 * 24;
    private static final int GRID_W = COLS * CELL;
    private static final int RIGHT_W = 130;
    private static final int GAP = 14;
    private static final int W = LEFT_W + GAP + GRID_W + GAP + RIGHT_W;
    private static final int TOP = 56;
    private static final int H = 212 + TOP;

    private static final int GRID_X = LEFT_W + GAP;
    private static final int RIGHT_X = GRID_X + GRID_W + GAP;
    private static final int GRID_Y = 42 + TOP;
    private static final int BELT_Y = GRID_Y + ROWS * CELL + 10;
    private static final int ARMOR_Y = BELT_Y;
    /** 7 Rust clothing slots: vertical column at the left edge, top to bottom. */
    private static final int WEAR_Y = ARMOR_Y;
    private static final WearSlot[] WEAR_ORDER = {WearSlot.HEAD, WearSlot.FACE, WearSlot.TORSO, WearSlot.CHEST,
            WearSlot.HANDS, WearSlot.PANTS, WearSlot.LEGS, WearSlot.FEET};
    private static final int OFFHAND_X = LEFT_W - CELL;
    private static final int OFFHAND_Y = ARMOR_Y - CELL - 8;
    private static final int CHAR_X = LEFT_W / 2;
    private static final String[] RES_IDS = {"projectile", "melee", "bite", "radiation", "cold", "explosion"};
    private static final int RES_SIZE = 18;
    private static final int RES_X = LEFT_W - RES_SIZE - 4;
    private static final int RES_Y = 34 + TOP;
    private static final int RES_STEP = 22;
    private static final int BODY_GREEN = 0x5522DD44;

    private static final int SLOT_BG = 0x88484844;
    private static final int SLOT_HOVER = 0xAA6A6A62;
    private static final int SLOT_BORDER = 0x55000000;
    private static final int PANEL_BG = 0x66000000;
    private static final int BTN = 0xDD4F4F46;
    private static final int BTN_HOVER = 0xDD6E6E60;
    private static final int TITLE_COLOR = 0xFFD2D2C4;
    private static final int SEL_BLUE = 0xCC2F78C8; // selected belt slot
    private static final int SEL_BLUE_HOVER = 0xEE4A93E0;
    private static final int SPLIT_W = 64;

    private final LocalPlayer player;
    private final InventoryMenu menu;
    private final List<int[]> slots = new ArrayList<>(); // {menuIndex, relX, relY, beltNumber(0=none)}

    private float scale = 1.0F;
    private int ox;
    private int oy;
    private long openedAt = 0L;
    private int hovered = -1;
    private WearSlot.Segment shownSegment = null;
    private CraftRecipes.Recipe quickHover = null;
    private final java.util.Map<Integer, int[]> centers = new java.util.HashMap<>();
    private final HoverLoot hoverLoot = new HoverLoot();
    private long lastClickTime = 0;
    private int lastClickSlot = -1;

    // smooth hover highlight: slot key -> 0..1
    private final java.util.Map<Integer, Float> hoverAmt = new java.util.HashMap<>();
    private long lastFrame = 0L;
    private float hoverStep = 1.0F;
    // split slider
    private int sel = -1;
    private int splitAmt = 1;
    private boolean sliderDrag = false;
    private boolean iconDrag = false;
    private int dragFrom = -1;
    private boolean draggedPick = false;
    private float modelYaw = 0.0F;
    private boolean modelDrag = false;
    private double dragX;
    private double dragY;

    public RustInventoryScreen(LocalPlayer player) {
        super(Component.translatable("container.crafting"));
        this.player = player;
        this.menu = player.inventoryMenu;
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = net.minecraft.Util.getMillis();
            RustFx.blurOn();
        }
        scale = Math.min(1.0F, Math.min(this.width / (W + 24.0F), this.height / (H + 24.0F)));
        float vw = this.width / scale;
        float vh = this.height / scale;
        ox = (int) ((vw - W) / 2);
        oy = (int) ((vh - H) / 2);

        slots.clear();
        // grid: main inventory (27) + hotbar 7-9 (3)
        for (int k = 0; k < COLS * ROWS; k++) {
            int idx = k < 27 ? 9 + k : 42 + (k - 27);
            int r = k / COLS;
            int c = k % COLS;
            slots.add(new int[] {idx, GRID_X + c * CELL, GRID_Y + r * CELL, 0});
        }
        // belt: hotbar 1-6
        for (int c = 0; c < 6; c++) {
            slots.add(new int[] {36 + c, GRID_X + c * CELL, BELT_Y, c + 1});
        }
        // clothing column: head, face, torso, chest, hands, legs, feet
        for (int i = 0; i < WEAR_ORDER.length; i++) {
            if (WearManager.injected(this.player) || !WEAR_ORDER[i].isExtra()) {
                slots.add(new int[] {WEAR_ORDER[i].menuIndex, i * CELL, WEAR_Y, 0});
            }
        }
        slots.add(new int[] {45, OFFHAND_X, OFFHAND_Y, 0});
    }

    // ---- coordinate helpers (virtual = scaled space) ----
    private double vx(double mx) { return mx / scale; }
    private double vy(double my) { return my / scale; }

    private int btnX() { return ox + GRID_X; }
    private int btnY() { return oy; }
    private int btnW() { return GRID_W; }
    private int btnH() { return 22; }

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

    private static ResourceLocation emptyIcon(int idx) {
        switch (idx) {
            case 5: return InventoryMenu.EMPTY_ARMOR_SLOT_HELMET;
            case 6: return InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE;
            case 7: return InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS;
            case 8: return InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS;
            case 45: return InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD;
            default: return null;
        }
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static int lerpColor(int a, int b, float t) {
        int r = 0;
        for (int sh = 24; sh >= 0; sh -= 8) {
            int ca = (a >>> sh) & 255;
            int cb = (b >>> sh) & 255;
            r |= (Math.round(ca + (cb - ca) * t) & 255) << sh;
        }
        return r;
    }

    /** eased hover amount of a cell (0 = idle, 1 = hovered); fades in and out instead of switching */
    private float hoverOf(int key, boolean over) {
        float cur = hoverAmt.getOrDefault(key, 0.0F);
        float target = over ? 1.0F : 0.0F;
        cur += (target - cur) * hoverStep;
        if (Math.abs(target - cur) < 0.01F) {
            cur = target;
        }
        if (cur == 0.0F) {
            hoverAmt.remove(key);
        } else {
            hoverAmt.put(key, cur);
        }
        return cur;
    }

    // ---- split panel (right side, next to the belt) ----
    private int splitX() { return ox + GRID_X; }
    private int splitY() { return oy + 46; }
    private int iconX() { return splitX() + SPLIT_W + 6; }

    private boolean overSlider(double mx, double my) {
        return mx >= splitX() - 2 && mx < splitX() + SPLIT_W + 2 && my >= splitY() && my < splitY() + BOX;
    }

    private boolean overSplitIcon(double mx, double my) {
        return mx >= iconX() && mx < iconX() + BOX && my >= splitY() && my < splitY() + BOX;
    }

    private int splitTotal() {
        return sel >= 0 ? menu.getSlot(sel).getItem().getCount() : 0;
    }

    private void setSliderFrom(double mx) {
        int t = splitTotal();
        float f = Mth.clamp((float) (mx - splitX()) / SPLIT_W, 0.0F, 1.0F);
        splitAmt = Mth.clamp(1 + Math.round(f * (t - 1)), 1, Math.max(1, t));
    }

    /** moves splitAmt items of slot sel into the empty slot dst using ordinary clicks */
    private void doSplit(int dst) {
        int t = splitTotal();
        int n = Mth.clamp(splitAmt, 1, t);
        int src = sel;
        sel = -1;
        click(src, 0, ClickType.PICKUP);
        if (n >= t) {
            click(dst, 0, ClickType.PICKUP);
        } else if (n <= t - n) {
            for (int i = 0; i < n; i++) {
                click(dst, 1, ClickType.PICKUP);
            }
            click(src, 0, ClickType.PICKUP);
        } else {
            for (int i = 0; i < t - n; i++) {
                click(src, 1, ClickType.PICKUP);
            }
            click(dst, 0, ClickType.PICKUP);
        }
    }

    private void bar(GuiGraphics g, int x, int y, float value, float max, int color, String text) {
        int w = RIGHT_W;
        g.fill(x, y, x + w, y + 14, 0x88000000);
        int fw = (int) (w * Mth.clamp(value / Math.max(max, 1.0F), 0.0F, 1.0F));
        g.fill(x, y, x + fw, y + 14, color);
        g.drawString(this.font, text, x + 20, y + 3, 0xFFFFFFFF, true);
    }

    @Override
    public void render(GuiGraphics g, int rawMx, int rawMy, float partial) {
        float fx = RustFx.fade(openedAt);
        long nowMs = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0L ? 0.016F : Mth.clamp((nowMs - lastFrame) / 1000.0F, 0.0F, 0.1F);
        lastFrame = nowMs;
        hoverStep = 1.0F - (float) Math.exp(-dt * 11.0F);
        if (sel >= 0) {
            ItemStack sst = menu.getSlot(sel).getItem();
            if (sst.getCount() < 2) {
                sel = -1;
                sliderDrag = false;
            } else {
                splitAmt = Mth.clamp(splitAmt, 1, sst.getCount());
            }
        }
        int mx = (int) vx(rawMx);
        int my = (int) vy(rawMy);

        g.pose().pushPose();
        float at = Mth.clamp((nowMs - openedAt) / 220.0F, 0.0F, 1.0F);
        float ease = 1.0F - (1.0F - at) * (1.0F - at) * (1.0F - at);
        g.pose().translate(-(1.0F - ease) * 70.0F, 0.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        // player name over the character
        g.drawString(this.font, this.player.getName(), ox + 4, oy + TOP + 2, 0xFFFFFFFF, true);

        // character preview (no panel, like Rust)
        {
            net.minecraft.world.entity.LivingEntity en = this.player;
            float b0 = en.yBodyRot, y0 = en.getYRot(), x0 = en.getXRot(), h0 = en.yHeadRotO, h1 = en.yHeadRot;
            en.yBodyRot = 180.0F + modelYaw;
            en.setYRot(180.0F + modelYaw);
            en.setXRot(0.0F);
            en.yHeadRot = en.getYRot();
            en.yHeadRotO = en.getYRot();
            InventoryScreen.renderEntityInInventory(g, ox + CHAR_X, oy + TOP + 160, 70,
                    new org.joml.Quaternionf().rotateZ((float) Math.PI), new org.joml.Quaternionf(), en);
            en.yBodyRot = b0;
            en.setYRot(y0);
            en.setXRot(x0);
            en.yHeadRotO = h0;
            en.yHeadRot = h1;
        }

        // body segment under the hovered clothing slot / under the mouse: green overlay
        int cx = ox + CHAR_X;
        int top = oy + TOP + 34;
        WearSlot hw = WearSlot.byMenuIndex(hovered);
        WearSlot.Segment seg = hw != null ? hw.segment() : null;
        if (seg == null && hovered < 0) {
            int rx = mx - cx;
            int ry = my - top;
            if (rx >= -16 && rx < 16 && ry >= 0 && ry < 31) {
                seg = WearSlot.Segment.HEAD;
            } else if (rx >= -32 && rx < 32 && ry >= 31 && ry < 79) {
                seg = WearSlot.Segment.BODY;
            } else if (rx >= -16 && rx < 16 && ry >= 79 && ry < 126) {
                seg = WearSlot.Segment.LEGS;
            }
        }
        if (seg != null) {
            int[] r = switch (seg) {
                case HEAD -> new int[] {-16, 0, 16, 31};
                case BODY -> new int[] {-16, 31, 16, 79, -32, 33, -16, 79, 16, 33, 32, 79};
                case LEGS -> new int[] {-16, 79, 16, 126};
            };
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            for (int i = 0; i + 3 < r.length; i += 4) {
                g.fill(cx + r[i], top + r[i + 1], cx + r[i + 2], top + r[i + 3], BODY_GREEN);
            }
            g.pose().popPose();
        }
        shownSegment = seg;

        // protection icons: the projectile row shows the armor of the hovered segment (average when none)
        for (int i = 0; i < RES_IDS.length; i++) {
            g.blit(new ResourceLocation(RustInventoryMod.MODID, "textures/gui/dmg_" + RES_IDS[i] + ".png"),
                    ox + RES_X, oy + RES_Y + i * RES_STEP, RES_SIZE, RES_SIZE, 0.0F, 0.0F, 20, 20, 20, 20);
        }
        String val = seg != null ? String.valueOf(WearManager.segmentArmor(this.player, seg))
                : String.valueOf(Math.round(SegmentArmor.average(this.player)));
        g.drawString(this.font, val, ox + RES_X - 4 - this.font.width(val), oy + RES_Y + 5,
                seg != null ? 0xFF55FF55 : 0xFFFFFFFF, true);

        int radIdx = 3;
        int radProt = ZoneSystem.protection(this.player, seg);
        String rv = String.valueOf(seg != null ? radProt : ZoneSystem.protection(this.player));
        g.drawString(this.font, rv, ox + RES_X - 4 - this.font.width(rv), oy + RES_Y + radIdx * RES_STEP + 5,
                seg != null ? 0xFF55FF55 : 0xFFFFFFFF, true);

        // INVENTORY title + grid backdrop
        g.drawString(this.font, Component.translatable("gui.rustinventory.inventory"),
                ox + GRID_X, oy + GRID_Y - 12, TITLE_COLOR, true);

        // slots
        hovered = -1;
        centers.clear();
        int selected = this.player.getInventory().selected;
        for (int[] s : slots) {
            int idx = s[0];
            int x = ox + s[1];
            int y = oy + s[2];
            boolean over = mx >= x && mx < x + BOX && my >= y && my < y + BOX;
            centers.put(idx, new int[] {x + BOX / 2, y + BOX / 2});
            if (over) {
                hovered = idx;
            }
            float hv = hoverOf(idx, over);
            boolean isSel = idx >= 36 && idx <= 44 && idx - 36 == selected;
            g.fill(x, y, x + BOX, y + BOX, isSel ? lerpColor(SEL_BLUE, SEL_BLUE_HOVER, hv) : lerpColor(SLOT_BG, SLOT_HOVER, hv));
            if (idx == sel) {
                outline(g, x, y, BOX, BOX, 0xCCFFFFFF);
            }
            ItemStack st = menu.getSlot(idx).getItem();
            if (st.isEmpty()) {
                WearSlot ws = WearSlot.byMenuIndex(idx);
                ResourceLocation icon = ws != null ? null : emptyIcon(idx);
                if (icon != null) {
                    TextureAtlasSprite sprite = this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(icon);
                    g.blit(x + 3, y + 3, 0, 16, 16, sprite);
                }
            } else {
                g.renderItem(st, x + 3, y + 3);
                g.renderItemDecorations(this.font, st, x + 3, y + 3);
            }
            if (s[3] > 0) {
                g.drawString(this.font, String.valueOf(s[3]), x + 2, y + 2, 0xFFE6E6D2, true);
            }
        }

        // quick craft (right): recipes that can be crafted right now
        quickHover = null;
        {
            int qx = ox + RIGHT_X;
            int qy = oy + GRID_Y;
            g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.craft.quick", "Быстрый крафт").getString().toUpperCase(),
                    qx, qy - 12, TITLE_COLOR, true);
            List<CraftRecipes.Recipe> ql = quickList();
            for (int k = 0; k < ql.size() && k < 20; k++) {
                int x = qx + (k % 4) * CELL;
                int y = qy + (k / 4) * CELL;
                boolean over = mx >= x && mx < x + BOX && my >= y && my < y + BOX;
                if (over) {
                    quickHover = ql.get(k);
                }
                g.fill(x, y, x + BOX, y + BOX, lerpColor(SLOT_BG, SLOT_HOVER, hoverOf(1000 + k, over)));
                g.renderItem(ql.get(k).stack(), x + 3, y + 3);
            }
        }

        // split slider: shown for the selected stack (left click on a stack of 2 or more)
        boolean overIcon = false;
        if (sel >= 0) {
            ItemStack sst = menu.getSlot(sel).getItem();
            int px = splitX();
            int py = splitY();
            g.drawString(this.font, Component.translatableWithFallback("gui.rustinventory.split", "РАЗДЕЛЕНИЕ")
                    .getString().toUpperCase() + "  " + splitAmt, px, py - 12, TITLE_COLOR, true);
            int ty = py + BOX / 2;
            g.fill(px, ty - 2, px + SPLIT_W, ty + 2, 0x99000000);
            int fillW = sst.getCount() <= 1 ? 0 : Math.round((splitAmt - 1) * (float) SPLIT_W / (sst.getCount() - 1));
            g.fill(px, ty - 2, px + fillW, ty + 2, 0xFF4A93E0);
            g.fill(px + fillW - 2, ty - 6, px + fillW + 3, ty + 6, 0xFFFFFFFF);
            overIcon = overSplitIcon(mx, my);
            int ix = iconX();
            g.fill(ix, py, ix + BOX, py + BOX, lerpColor(SLOT_BG, SLOT_HOVER, hoverOf(2000, overIcon)));
            ItemStack shown = sst.copy();
            shown.setCount(splitAmt);
            g.renderItem(shown, ix + 3, py + 3);
            g.renderItemDecorations(this.font, shown, ix + 3, py + 3);
        }

        // hover-loot wheel
        boolean hasItem = hovered >= 0 && !menu.getSlot(hovered).getItem().isEmpty();
        hoverLoot.update(hovered, hasItem, menu.getCarried().isEmpty() && HoverLoot.holding(),
                i -> !menu.getSlot(i).getItem().isEmpty(), this::quickMove);
        hoverLoot.draw(g, centers);

        // the split icon follows the cursor while it is dragged
        if (iconDrag && sel >= 0) {
            ItemStack shown = menu.getSlot(sel).getItem().copy();
            shown.setCount(splitAmt);
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 232.0F);
            g.renderItem(shown, mx - 8, my - 8);
            g.renderItemDecorations(this.font, shown, mx - 8, my - 8);
            g.pose().popPose();
        }

        // carried stack follows the cursor
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 232.0F);
            g.renderItem(carried, mx - 8, my - 8);
            g.renderItemDecorations(this.font, carried, mx - 8, my - 8);
            g.pose().popPose();
        }

        g.pose().popPose();

        // protection icon tooltip
        for (int i = 0; i < RES_IDS.length; i++) {
            int ix = ox + RES_X;
            int iy = oy + RES_Y + i * RES_STEP;
            if (mx >= ix && mx < ix + RES_SIZE && my >= iy && my < iy + RES_SIZE) {
                Component tip = Component.translatable("gui.rustinventory.res." + RES_IDS[i]);
                if (i == 0) {
                    tip = tip.copy().append(Component.literal("  " + val).withStyle(net.minecraft.ChatFormatting.GREEN));
                } else if (RES_IDS[i].equals("radiation")) {
                    tip = tip.copy().append(Component.literal("  " + ZoneSystem.protection(this.player))
                            .withStyle(net.minecraft.ChatFormatting.GREEN));
                    if (RadNet.clientLevel() > 0) {
                        tip = tip.copy().append(Component.literal("  (" + RadNet.clientLevel() + ")")
                                .withStyle(net.minecraft.ChatFormatting.RED));
                    }
                } else {
                    tip = tip.copy().append(Component.literal("  —").withStyle(net.minecraft.ChatFormatting.GRAY));
                }
                g.renderTooltip(this.font, tip, rawMx, rawMy);
            }
        }

        // tooltip in real screen space
        if (overIcon && !iconDrag && carried.isEmpty()) {
            g.renderTooltip(this.font, Component.translatableWithFallback("gui.rustinventory.split.hint",
                    "Перетяните иконку в пустой слот"), rawMx, rawMy);
        }
        if (quickHover != null && carried.isEmpty()) {
            g.renderTooltip(this.font, quickHover.stack().getHoverName(), rawMx, rawMy);
        }
        if (carried.isEmpty() && hovered >= 0) {
            ItemStack hs = menu.getSlot(hovered).getItem();
            if (!hs.isEmpty()) {
                g.renderTooltip(this.font, hs, rawMx, rawMy);
            } else if (WearSlot.byMenuIndex(hovered) != null) {
                g.renderTooltip(this.font, Component.translatable(
                        "gui.rustinventory.slot." + WearSlot.byMenuIndex(hovered).id), rawMx, rawMy);
            }
        }
    }

    private List<CraftRecipes.Recipe> quickList() {
        List<CraftRecipes.Recipe> l = new ArrayList<>();
        for (CraftRecipes.Recipe r : CraftRecipes.valid(null)) {
            if (CraftRecipes.canCraft(this.player, r, 1)) {
                l.add(r);
            }
        }
        return l;
    }

    private void click(int slot, int button, ClickType type) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, this.player);
        }
    }

    @Override
    public boolean mouseClicked(double rawMx, double rawMy, int button) {
        double mx = vx(rawMx);
        double my = vy(rawMy);
        if (button == 0 && sel >= 0 && menu.getCarried().isEmpty()) {
            if (overSplitIcon(mx, my)) {
                iconDrag = true;
                return true;
            }
            if (overSlider(mx, my)) {
                sliderDrag = true;
                setSliderFrom(mx);
                return true;
            }
        }
        if (button == 0 && quickHover != null) {
            CraftNet.queue(quickHover.id(), 1);
            return true;
        }
        if (button == 0 && menu.getCarried().isEmpty() && slotAt(mx, my) < 0
                && mx >= ox + CHAR_X - 44 && mx < ox + CHAR_X + 44 && my >= oy + TOP + 30 && my < oy + TOP + 170) {
            modelDrag = true;
            return true;
        }
        int s = slotAt(mx, my);
        if (s >= 0) {
            long now = System.currentTimeMillis();
            boolean dbl = button == 0 && s == lastClickSlot && now - lastClickTime < 250L;
            lastClickTime = now;
            lastClickSlot = s;
            if (hasShiftDown()) {
                ItemStack under = menu.getSlot(s).getItem();
                if (menu.getCarried().isEmpty() && WearSlot.of(under) != null && WearSlot.byMenuIndex(s) == null) {
                    quickMove(s);
                } else {
                    click(s, button, ClickType.QUICK_MOVE);
                }
            } else if (button == 1 && menu.getCarried().isEmpty() && !menu.getSlot(s).getItem().isEmpty()) {
                // hold RMB: hover-loot wheel (handled in render)
            } else if (dbl && !menu.getCarried().isEmpty()) {
                click(s, button, ClickType.PICKUP_ALL);
            } else if (button == 0 && menu.getCarried().isEmpty() && s >= 9 && s <= 44
                    && menu.getSlot(s).getItem().getCount() > 1) {
                // a stack: select it (the slider appears); dragging it away picks it up
                sel = s;
                splitAmt = Math.max(1, menu.getSlot(s).getItem().getCount() / 2);
                dragFrom = s;
                dragX = mx;
                dragY = my;
            } else {
                click(s, button, ClickType.PICKUP);
            }
            return true;
        }
        boolean outside = mx < ox - 6 || mx > ox + W + 6 || my < oy - 6 || my > oy + H + 6;
        if (!menu.getCarried().isEmpty()) {
            // any click outside the slots (LMB or RMB) throws the whole carried stack out
            click(-999, 0, ClickType.PICKUP);
            return true;
        }
        return super.mouseClicked(rawMx, rawMy, button);
    }

    @Override
    public boolean mouseDragged(double rawMx, double rawMy, int button, double dx, double dy) {
        double mx = vx(rawMx);
        double my = vy(rawMy);
        if (button == 0) {
            if (modelDrag) {
                modelYaw += (float) dx / scale * 1.6F;
                return true;
            }
            if (sliderDrag) {
                setSliderFrom(mx);
                return true;
            }
            if (dragFrom >= 0 && menu.getCarried().isEmpty()
                    && Math.abs(mx - dragX) + Math.abs(my - dragY) > 4.0D) {
                click(dragFrom, 0, ClickType.PICKUP);
                draggedPick = true;
                dragFrom = -1;
                return true;
            }
        }
        return super.mouseDragged(rawMx, rawMy, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double rawMx, double rawMy, int button) {
        double mx = vx(rawMx);
        double my = vy(rawMy);
        if (button == 0) {
            dragFrom = -1;
            if (modelDrag) {
                modelDrag = false;
                return true;
            }
            if (sliderDrag) {
                sliderDrag = false;
                return true;
            }
            if (iconDrag) {
                iconDrag = false;
                int d = slotAt(mx, my);
                if (sel >= 0 && d >= 9 && d <= 44 && d != sel && menu.getSlot(d).getItem().isEmpty()) {
                    doSplit(d);
                }
                return true;
            }
            if (draggedPick) {
                draggedPick = false;
                int d = slotAt(mx, my);
                if (d >= 0 && !menu.getCarried().isEmpty()) {
                    click(d, 0, ClickType.PICKUP);
                }
                return true;
            }
        }
        return super.mouseReleased(rawMx, rawMy, button);
    }

    /** Fast move: storage -> first free belt slot, belt/armor/other -> normal quick move. */
    private void quickMove(int idx) {
        ItemStack st = menu.getSlot(idx).getItem();
        RustSounds.play(st);
        WearSlot own = WearManager.targetSlot(this.player, st);
        if (own != null && WearSlot.byMenuIndex(idx) == null && own.menuIndex < menu.slots.size()) {
            // clothing in storage: pick up, drop into its own slot (swaps), put the old piece back
            click(idx, 0, ClickType.PICKUP);
            click(own.menuIndex, 0, ClickType.PICKUP);
            click(idx, 0, ClickType.PICKUP);
            return;
        }
        int belt = ClientConfig.BELT_SIZE.get();
        boolean inBelt = idx >= 36 && idx < 36 + belt;
        boolean storage = (idx >= 9 && idx <= 35) || (idx >= 36 + belt && idx <= 44);
        if (storage && !(st.getItem() instanceof ArmorItem)) {
            for (int i = 0; i < belt; i++) {
                if (this.player.getInventory().getItem(i).isEmpty()) {
                    click(idx, i, ClickType.SWAP);
                    return;
                }
            }
            click(idx, 0, ClickType.QUICK_MOVE);
        } else if (inBelt || storage || idx >= 0) {
            click(idx, 0, ClickType.QUICK_MOVE);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.minecraft != null) {
            if (CraftKeys.KEY.matches(key, scan)) {
                this.minecraft.setScreen(new RustCraftScreen(this.player));
                return true;
            }
            if (this.minecraft.options.keyInventory.matches(key, scan)) {
                this.onClose();
                return true;
            }
            if (hovered >= 0) {
                if (key == GLFW.GLFW_KEY_H && menu.getCarried().isEmpty()) {
                    return true; // hold H: hover-loot wheel (handled in render)
                }
                for (int i = 0; i < 9; i++) {
                    if (this.minecraft.options.keyHotbarSlots[i].matches(key, scan)) {
                        click(hovered, i, ClickType.SWAP);
                        return true;
                    }
                }
                if (this.minecraft.options.keySwapOffhand.matches(key, scan)) {
                    click(hovered, 40, ClickType.SWAP);
                    return true;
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
