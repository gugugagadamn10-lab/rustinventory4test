package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

/**
 * Q (can be changed in the controls) opens the craft menu straight from the game, without the inventory.
 * The vanilla drop key is Q too, so it is unbound once (it can be bound again in the controls; items can still be
 * dropped from the inventory screen).
 */
public final class CraftOpenKey {
    public static final KeyMapping KEY = new KeyMapping("key.rustinventory.craft_open", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, "key.categories.rustinventory");

    private CraftOpenKey() {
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
                try {
                    Path flag = FMLPaths.CONFIGDIR.get().resolve("rustinventory-craft-key.flag");
                    if (Files.exists(flag)) {
                        return;
                    }
                    var o = Minecraft.getInstance().options;
                    if (o.keyDrop.getKey().getValue() == GLFW.GLFW_KEY_Q) {
                        o.keyDrop.setKey(InputConstants.UNKNOWN);
                    }
                    KeyMapping.resetMapping();
                    o.save();
                    Files.writeString(flag, "applied");
                } catch (Exception ex) {
                    // the key stays shared with the drop key
                }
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
                if (mc.screen == null && mc.player != null && mc.level != null && !mc.player.isSpectator()) {
                    mc.setScreen(new RustCraftScreen(mc.player));
                }
            }
        }
    }
}
