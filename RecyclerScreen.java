package com.rustinv;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import java.util.List;

/** Rust-style recycler screen. */
public class RecyclerScreen extends AbstractContainerScreen<RecyclerMenu> {
    private static final int PANEL = 0xDD1F1F1C, BAR = 0xFF3A3A34, SLOT = 0xFF4A4A42, SLOT_IN = 0xFF2E2E29, TEXT = 0xFFD2D2C4;
    private static final int GREEN = 0xFF6B9A2A, GREEN_H = 0xFF84B83A, RED = 0xFFA2412A, RED_H = 0xFFC2533A;

    public RecyclerScreen(RecyclerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 222;
        this.inventoryLabelY = 1000;
        this.titleLabelY = 1000;
    }

    private boolean overButton(double mx, double my) {
        return mx >= leftPos + 8 && mx < leftPos + 78 && my >= topPos + 102 && my < topPos + 124;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && overButton(mx, my)) {
            if (minecraft != null && minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            return true;
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }

    private void header(GuiGraphics g, int y, String key) {
        g.fill(leftPos + 4, topPos + y, leftPos + imageWidth - 4, topPos + y + 12, BAR);
        g.drawString(font, Component.translatable(key), leftPos + 8, topPos + y + 2, TEXT, false);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL);
        g.drawString(font, Component.translatable("gui.rustinventory.recycler.title").getString().toUpperCase(), leftPos + 6, topPos + 6, TEXT, false);
        header(g, 17, "gui.rustinventory.recycler.input");
        header(g, 53, "gui.rustinventory.recycler.output");
        header(g, 89, "gui.rustinventory.recycler.control");
        for (Slot s : menu.slots) {
            g.fill(leftPos + s.x - 1, topPos + s.y - 1, leftPos + s.x + 17, topPos + s.y + 17, SLOT);
            g.fill(leftPos + s.x, topPos + s.y, leftPos + s.x + 16, topPos + s.y + 16, SLOT_IN);
        }
        boolean on = menu.isRunning();
        boolean hov = overButton(mx, my);
        int col = on ? (hov ? RED_H : RED) : (hov ? GREEN_H : GREEN);
        g.fill(leftPos + 8, topPos + 102, leftPos + 78, topPos + 124, col);
        g.drawCenteredString(font, Component.translatable(on ? "gui.rustinventory.recycler.stop" : "gui.rustinventory.recycler.start"),
                leftPos + 43, topPos + 109, 0xFFFFFFFF);
        Component status = Component.translatable(on ? "gui.rustinventory.recycler.on" : "gui.rustinventory.recycler.off");
        List<FormattedCharSequence> lines = font.split(FormattedText.of(status.getString()), 86);
        for (int i = 0; i < lines.size() && i < 4; i++) g.drawString(font, lines.get(i), leftPos + 84, topPos + 100 + i * 10, 0xFFAAAAAA, false);
        if (on) {
            int w = (int) (70.0F * menu.progress() / RecyclerBE.CYCLE);
            g.fill(leftPos + 8, topPos + 126, leftPos + 78, topPos + 130, SLOT_IN);
            g.fill(leftPos + 8, topPos + 126, leftPos + 8 + w, topPos + 130, GREEN);
        }
    }
}
