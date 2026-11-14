package com.rustinv;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Rename a sleeping bag (like the Rust window: a title, a text field, CANCEL and CHANGE NAME). */
public class BagRenameScreen extends Screen {
    private static final int FIELD_W = 200;
    private final int entityId;
    private final String oldName;
    private EditBox box;
    private int fx;
    private int fy;

    public BagRenameScreen(int entityId, String name) {
        super(Component.literal("rename"));
        this.entityId = entityId;
        this.oldName = name;
    }

    @Override
    protected void init() {
        this.fx = (this.width - FIELD_W) / 2;
        this.fy = this.height / 2 - 4;
        this.box = new EditBox(this.font, this.fx + 4, this.fy + 8, FIELD_W - 8, 14, Component.literal("name"));
        this.box.setBordered(false);
        this.box.setMaxLength(24);
        this.box.setTextColor(0xFFFFFFFF);
        this.box.setValue(this.oldName);
        this.addRenderableWidget(this.box);
        this.setInitialFocus(this.box);
    }

    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void confirm() {
        String n = this.box.getValue().trim();
        if (!n.isEmpty() && !n.equals(this.oldName)) {
            BagNet.CH.sendToServer(new BagNet.RenameMsg(this.entityId, n));
        }
        this.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, this.width, this.height, 0xCC1A1812);
        String title = Component.translatableWithFallback("gui.rustinventory.bag.rename", "ПЕРЕИМЕНОВАТЬ СПАЛЬНИК")
                .getString();
        g.pose().pushPose();
        g.pose().translate(this.width / 2.0F, this.height / 2.0F - 50.0F, 0.0F);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        g.drawString(this.font, title, -this.font.width(title) / 2, 0, 0xFFD2D2C4, false);
        g.pose().popPose();
        g.fill(this.fx, this.fy, this.fx + FIELD_W, this.fy + 28, 0xFF8E8A80);
        int by = this.fy + 32;
        int bw = FIELD_W / 2 - 2;
        boolean oc = over(mx, my, this.fx, by, bw, 22);
        boolean ok = over(mx, my, this.fx + bw + 4, by, bw, 22);
        g.fill(this.fx, by, this.fx + bw, by + 22, oc ? 0xFFC9695B : 0xFFB5574A);
        g.fill(this.fx + bw + 4, by, this.fx + FIELD_W, by + 22, ok ? 0xFF98B35A : 0xFF85A04D);
        String c = Component.translatableWithFallback("gui.rustinventory.bag.cancel", "ОТМЕНА").getString();
        String o = Component.translatableWithFallback("gui.rustinventory.bag.confirm", "Изменить имя").getString();
        g.drawString(this.font, c, this.fx + (bw - this.font.width(c)) / 2, by + 7, 0xFFFFFFFF, true);
        g.drawString(this.font, o, this.fx + bw + 4 + (bw - this.font.width(o)) / 2, by + 7, 0xFFFFFFFF, true);
        super.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int by = this.fy + 32;
        int bw = FIELD_W / 2 - 2;
        if (button == 0 && over(mx, my, this.fx, by, bw, 22)) {
            this.onClose();
            return true;
        }
        if (button == 0 && over(mx, my, this.fx + bw + 4, by, bw, 22)) {
            this.confirm();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            this.confirm();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
