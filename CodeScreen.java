package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The code lock keypad (after the Rust one): digits 7 8 9 / 4 5 6 / 1 2 3 / clear 0 erase and a LAST button that
 * types the code you used last. Four digits are sent automatically.
 * mode 0: the lock was just installed, this code becomes the master code. mode 1: enter the code to get access.
 */
public class CodeScreen extends Screen {
    /** the code typed last on this client (LAST button / R) */
    private static String lastCode = "";

    private static final int KEY_W = 38;
    private static final int KEY_H = 26;
    private static final int GAP = 3;
    private static final String[] KEYS = {"7", "8", "9", "4", "5", "6", "1", "2", "3", "C", "0", "<"};

    private final int entityId;
    private final int mode;
    private final StringBuilder code = new StringBuilder();

    public CodeScreen(int entityId, int mode) {
        super(Component.literal(mode == 0 ? "МАСТЕР-КОД" : "ВВЕДИТЕ КОД"));
        this.entityId = entityId;
        this.mode = mode;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() {
        return this.width / 2 - (3 * KEY_W + 2 * GAP) / 2;
    }

    private int top() {
        return this.height / 2 - 70;
    }

    private void press(String k) {
        switch (k) {
            case "C" -> this.code.setLength(0);
            case "<" -> {
                if (this.code.length() > 0) {
                    this.code.setLength(this.code.length() - 1);
                }
            }
            case "LAST" -> {
                if (lastCode.length() == 4) {
                    this.code.setLength(0);
                    this.code.append(lastCode);
                }
            }
            default -> {
                if (this.code.length() < 4) {
                    this.code.append(k);
                }
            }
        }
        if (this.code.length() == 4) {
            lastCode = this.code.toString();
            BuildSystem.CH.sendToServer(new BuildSystem.CodeMsg(this.entityId, this.mode, lastCode));
            this.onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int l = left();
        int t = top() + 52;
        for (int i = 0; i < KEYS.length; i++) {
            int x = l + (i % 3) * (KEY_W + GAP);
            int y = t + (i / 3) * (KEY_H + GAP);
            if (mx >= x && mx < x + KEY_W && my >= y && my < y + KEY_H) {
                press(KEYS[i]);
                return true;
            }
        }
        int ly = t + 4 * (KEY_H + GAP);
        if (mx >= l && mx < l + 3 * KEY_W + 2 * GAP && my >= ly && my < ly + KEY_H) {
            press("LAST");
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c >= '0' && c <= '9') {
            press(String.valueOf(c));
            return true;
        }
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            press("<");
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) {
            press("LAST");
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.renderBackground(g);
        int l = left();
        int t = top();
        int w = 3 * KEY_W + 2 * GAP;
        g.drawCenteredString(this.font, this.title, this.width / 2, t, 0xFFE6E0D4);
        // the typed digits
        g.fill(l, t + 16, l + w, t + 46, 0xAA1E1E1E);
        for (int i = 0; i < 4; i++) {
            int bx = l + 4 + i * ((w - 8) / 4);
            g.fill(bx, t + 21, bx + (w - 8) / 4 - 4, t + 41, 0xAA3A3A3A);
            if (i < this.code.length()) {
                String s = this.mode == 0 ? String.valueOf(this.code.charAt(i)) : "*";
                g.drawCenteredString(this.font, s, bx + ((w - 8) / 4 - 4) / 2, t + 27, 0xFFFFFFFF);
            }
        }
        int ky = t + 52;
        for (int i = 0; i < KEYS.length; i++) {
            int x = l + (i % 3) * (KEY_W + GAP);
            int y = ky + (i / 3) * (KEY_H + GAP);
            boolean hot = mx >= x && mx < x + KEY_W && my >= y && my < y + KEY_H;
            g.fill(x, y, x + KEY_W, y + KEY_H, hot ? 0xCC6A6A6A : 0xAA3D3D3D);
            String label = KEYS[i].equals("<") ? "←" : KEYS[i];
            g.drawCenteredString(this.font, label, x + KEY_W / 2, y + 9, hot ? 0xFFFFFFFF : 0xFFB9B4A8);
        }
        int ly = ky + 4 * (KEY_H + GAP);
        boolean hot = mx >= l && mx < l + w && my >= ly && my < ly + KEY_H;
        g.fill(l, ly, l + w, ly + KEY_H, hot ? 0xCC6A6A6A : 0xAA3D3D3D);
        g.drawCenteredString(this.font, "↺  ПОСЛЕДНИЙ", l + w / 2, ly + 9, hot ? 0xFFFFFFFF : 0xFFB9B4A8);
        if (hot) {
            String tip = "Ввести последний использованный код (или нажми R)";
            int tw = this.font.width(tip);
            g.fill(mx + 6, my - 2, mx + 12 + tw, my + 11, 0xFF2F7FC4);
            g.drawString(this.font, tip, mx + 9, my + 1, 0xFFFFFFFF, false);
        }
    }
}
