package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class WearClientEvents {
    private WearClientEvents() {
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Forge {
        @SubscribeEvent
        public static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
            ClientWear.clear();
            if (e.getPlayer() != null) {
                WearManager.inject(e.getPlayer());
            }
        }

        @SubscribeEvent
        public static void onClone(ClientPlayerNetworkEvent.Clone e) {
            if (e.getNewPlayer() != null) {
                WearManager.inject(e.getNewPlayer());
            }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientWear.clear();
        }

        /** safety net: make sure the local menu has the extra slots */
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (e.phase == TickEvent.Phase.END && p != null && !WearManager.injected(p)) {
                WearManager.inject(p);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Mod_ {
        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers e) {
            for (String skin : new String[] {"default", "slim"}) {
                PlayerRenderer r = e.getSkin(skin);
                if (r != null) {
                    r.addLayer(new WearLayer(r));
                }
            }
        }
    }
}
