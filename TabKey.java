package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/** One-time: inventory key -> Tab, player list -> O (so they don't clash). Later rebinding is respected. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TabKey {
    private TabKey() {
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            if (ClientConfig.TAB_APPLIED.get()) return;
            var o = Minecraft.getInstance().options;
            o.keyInventory.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_TAB));
            if (o.keyPlayerList.getKey().getValue() == GLFW.GLFW_KEY_TAB)
                o.keyPlayerList.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_O));
            KeyMapping.resetMapping();
            o.save();
            ClientConfig.TAB_APPLIED.set(true);
            ClientConfig.TAB_APPLIED.save();
        });
    }
}
