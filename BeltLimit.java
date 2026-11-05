package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Limits the held slot to the first N hotbar slots (beltSize). Survival/adventure only. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class BeltLimit {
    private static int last = 0;

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        int belt = ClientConfig.BELT_SIZE.get();
        if (belt >= 9 || mc.screen != null || !RustHud.active()) {
            return;
        }
        double d = event.getScrollDelta();
        if (d == 0.0D) {
            return;
        }
        Inventory inv = mc.player.getInventory();
        int step = d > 0 ? -1 : 1;
        int cur = inv.selected >= belt ? 0 : inv.selected;
        inv.selected = Math.floorMod(cur + step, belt);
        last = inv.selected;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        int belt = ClientConfig.BELT_SIZE.get();
        if (belt >= 9 || !RustHud.active()) {
            return;
        }
        Inventory inv = mc.player.getInventory();
        if (inv.selected >= belt) {
            inv.selected = last < belt ? last : 0;
        }
        last = inv.selected;
    }
}
