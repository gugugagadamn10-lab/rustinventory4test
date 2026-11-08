package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEvents {
    private static int stage = 0;
    private static InputConstants.Key key;

    /** Replace the vanilla survival inventory with the Rust-style one. */
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen ns = event.getNewScreen();
        if (ns instanceof AbstractContainerScreen<?> acs
                && ns.getClass().getName().equals("de.maxhenkel.corpse.gui.CorpseInventoryScreen")
                && Minecraft.getInstance().player != null && !Minecraft.getInstance().player.isSpectator()) {
            event.setNewScreen(new RustLootScreen(acs.getMenu(), acs.getTitle()));
            return;
        }
        if (ns instanceof CrateScreen cs && Minecraft.getInstance().player != null) {
            event.setNewScreen(new RustLootScreen(cs.getMenu(), cs.getTitle()));
            return;
        }
        if (ns instanceof AbstractContainerScreen<?> acs2
                && ns.getClass().getName().equals("noppes.npcs.client.gui.player.GuiNPCTrader")
                && Minecraft.getInstance().player != null && !Minecraft.getInstance().player.isSpectator()) {
            event.setNewScreen(new RustShopScreen(acs2.getMenu(), Component.translatable("gui.rustinventory.shop")));
            return;
        }
        if (ns instanceof ContainerScreen cs && Minecraft.getInstance().player != null
                && !Minecraft.getInstance().player.isSpectator()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.hitResult instanceof BlockHitResult bhr && mc.level != null
                    && mc.level.getBlockState(bhr.getBlockPos()).is(Blocks.BARREL)) {
                event.setNewScreen(new RustLootScreen(cs.getMenu(), Component.translatable("gui.rustinventory.heli_crate")));
                return;
            }
            if (mc.hitResult instanceof BlockHitResult bhr2 && mc.level != null) {
                var st = mc.level.getBlockState(bhr2.getBlockPos());
                if (st.is(Blocks.CHEST) || st.is(Blocks.TRAPPED_CHEST) || st.is(Blocks.ENDER_CHEST)) {
                    event.setNewScreen(new RustLootScreen(cs.getMenu(), cs.getTitle()));
                    return;
                }
            }
        }
        if (event.getNewScreen() != null && event.getNewScreen().getClass() == InventoryScreen.class) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null && !player.isCreative() && !player.isSpectator()) {
                event.setNewScreen(new RustInventoryScreen(player));
            }
        }
    }

    /** Called by the CRAFT button: press the key on the next ticks, after the screen is closed. */
    public static void pressKeyLater(int glfwKey) {
        key = InputConstants.Type.KEYSYM.getOrCreate(glfwKey);
        stage = 1;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || stage == 0 || key == null) {
            return;
        }
        if (stage == 1) {
            KeyMapping.set(key, true);
            KeyMapping.click(key);
            stage = 2;
        } else {
            KeyMapping.set(key, false);
            stage = 0;
        }
    }
}
