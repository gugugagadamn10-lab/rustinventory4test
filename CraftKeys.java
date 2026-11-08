package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/** Craft menu key (Q). The vanilla drop key is moved to G once so they don't clash. */
public final class CraftKeys {
    public static final KeyMapping KEY = new KeyMapping("key.rustinventory.craft", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Q, "key.categories.rustinventory");

    private CraftKeys() {
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(KEY);
        }

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                if (ClientConfig.CRAFT_APPLIED.get()) {
                    return;
                }
                var o = Minecraft.getInstance().options;
                if (o.keyDrop.getKey().getValue() == GLFW.GLFW_KEY_Q) {
                    o.keyDrop.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_G));
                }
                KeyMapping.resetMapping();
                o.save();
                ClientConfig.CRAFT_APPLIED.set(true);
                ClientConfig.CRAFT_APPLIED.save();
            });
        }
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) {
                if (mc.screen == null && mc.player != null && !mc.player.isSpectator()) {
                    mc.setScreen(new RustCraftScreen(mc.player));
                }
            }
        }
    }
}
