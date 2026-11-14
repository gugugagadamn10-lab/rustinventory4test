package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

/**
 * Door key (F by default, can be changed in the controls). The vanilla "swap hands" key is F too, so it is unbound once
 * (it can be bound again in the controls).
 */
public final class DoorKeys {
    public static final KeyMapping KEY = new KeyMapping("key.rustinventory.door", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F, "key.categories.rustinventory");

    private DoorKeys() {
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
                    Path flag = FMLPaths.CONFIGDIR.get().resolve("rustinventory-door-key.flag");
                    if (Files.exists(flag)) {
                        return;
                    }
                    var o = Minecraft.getInstance().options;
                    if (o.keySwapOffhand.getKey().getValue() == GLFW.GLFW_KEY_F) {
                        o.keySwapOffhand.setKey(InputConstants.UNKNOWN);
                    }
                    KeyMapping.resetMapping();
                    o.save();
                    Files.writeString(flag, "applied");
                } catch (Exception ex) {
                    // key stays shared with swap hands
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
                    if (LootBagEntity.aimed(mc.level, mc.player, BuildSystem.DOOR_REACH) != null) {
                        BuildSystem.CH.sendToServer(new BuildSystem.Msg(6, 0));
                        continue;
                    }
                    BuildLogic.Hit h = BuildLogic.raycast(mc.level, mc.player, BuildSystem.DOOR_REACH);
                    if (h != null && h.ent != null && (h.ent.kind().isDoor() || h.ent.kind() == BuildPiece.CHEST
                            || h.ent.kind() == BuildPiece.FURNACE || h.ent.kind() == BuildPiece.SLEEPING_BAG)) {
                        BuildSystem.CH.sendToServer(new BuildSystem.Msg(6, 0));
                    }
                }
            }
        }
    }
}
