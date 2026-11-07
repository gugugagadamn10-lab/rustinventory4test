package com.rustinv;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public class BoatScreen extends AbstractContainerScreen<BoatMenu> {
    private Button engine;

    public BoatScreen(BoatMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        engine = addRenderableWidget(Button.builder(label(), b -> {
            if (minecraft != null && minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        }).bounds(leftPos + 70, topPos + 34, 98, 20).build());
    }

    private Component label() {
        boolean on = menu.boat != null && menu.boat.isEngineOn();
        return Component.translatable(on ? "gui.rustinventory.boat.stop" : "gui.rustinventory.boat.start");
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (engine != null) engine.setMessage(label());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xEE262626);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xEE3A3A3A);
        for (Slot s : menu.slots) {
            g.fill(leftPos + s.x - 1, topPos + s.y - 1, leftPos + s.x + 17, topPos + s.y + 17, 0xFF1A1A1A);
            g.fill(leftPos + s.x, topPos + s.y, leftPos + s.x + 16, topPos + s.y + 16, 0xFF555555);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0xFFFFFF, false);
        g.drawString(font, Component.translatable("gui.rustinventory.boat.fuel"), 8, 22, 0xBBBBBB, false);
        boolean on = menu.boat != null && menu.boat.isEngineOn();
        g.drawString(font, Component.translatable(on ? "gui.rustinventory.boat.on" : "gui.rustinventory.boat.off"),
                70, 58, on ? 0x55FF55 : 0xFF5555, false);
    }
}
