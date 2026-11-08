package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client copy of the craft queue; the head timer counts down locally between server syncs. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCraft {
    public static final List<CraftRecipes.Recipe> QUEUE = new ArrayList<>();
    public static int head = 0;

    private ClientCraft() {
    }

    public static void set(List<String> ids, int headLeft) {
        QUEUE.clear();
        for (String id : ids) {
            CraftRecipes.Recipe r = CraftRecipes.byId(id);
            if (r != null) {
                QUEUE.add(r);
            }
        }
        head = headLeft;
    }

    public static float secondsLeft() {
        return Math.max(0, head) / 20.0F;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.END && !QUEUE.isEmpty() && head > 0 && !Minecraft.getInstance().isPaused()) {
            head--;
        }
    }
}
