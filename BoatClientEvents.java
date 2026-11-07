package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Boat interaction on the "pickupkey" mod's key (E), with a hint under the crosshair. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BoatClientEvents {
    private static KeyMapping key;
    private static boolean looked;

    private BoatClientEvents() {
    }

    private static KeyMapping key() {
        if (!looked) {
            looked = true;
            try {
                Object o = Class.forName("com.example.pickupkey.client.ClientEvents").getField("PICKUP_KEY").get(null);
                if (o instanceof KeyMapping k) key = k;
            } catch (Throwable ignored) {
            }
        }
        return key;
    }

    private static RustBoat target(Minecraft mc) {
        if (mc.player == null || mc.screen != null || mc.player.isSpectator()) return null;
        if (mc.hitResult instanceof EntityHitResult r && r.getEntity() instanceof RustBoat b
                && mc.player.distanceTo(b) < 6.0F) return b;
        return null;
    }

    private static net.minecraft.core.BlockPos cloth(Minecraft mc) {
        if (mc.level != null && mc.hitResult instanceof BlockHitResult r && r.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && (mc.level.getBlockState(r.getBlockPos()).getBlock() instanceof ClothBushBlock
                    || (mc.level.getBlockState(r.getBlockPos()).getBlock() instanceof LootCrateBlock
                        && mc.level.getBlockState(r.getBlockPos()).getValue(LootCrateBlock.ACTIVE)))
                && mc.player.distanceToSqr(r.getLocation()) < 25) return r.getBlockPos();
        return null;
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key e) {
        KeyMapping k = key();
        if (k == null || e.getAction() != 1) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && cloth(mc) != null) {
            if (k.isActiveAndMatches(InputConstants.getKey(e.getKey(), e.getScanCode())))
                BoatNet.CHANNEL.sendToServer(new BoatNet.Cloth(cloth(mc)));
            return;
        }
        RustBoat b = target(mc);
        if (b == null) return;
        if (k.isActiveAndMatches(InputConstants.getKey(e.getKey(), e.getScanCode()))) {
            BoatNet.CHANNEL.sendToServer(new BoatNet.Use(b.getId()));
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        KeyMapping k = key();
        Minecraft mc = Minecraft.getInstance();
        if (k == null || mc.options.hideGui) return;
        if (mc.player != null && mc.screen == null && cloth(mc) != null) {
            e.getGuiGraphics().drawCenteredString(mc.font, Component.translatable(mc.level.getBlockState(cloth(mc)).getBlock() instanceof LootCrateBlock ? "gui.rustinventory.crate.hint" : "gui.rustinventory.cloth.hint", k.getTranslatedKeyMessage()),
                    e.getWindow().getGuiScaledWidth() / 2, e.getWindow().getGuiScaledHeight() / 2 + 14, 0xFFFFFF);
            return;
        }
        RustBoat b = target(mc);
        if (b == null) return;
        String id = b.hitsMotor(mc.player) ? "gui.rustinventory.boat.hint_motor"
                : (b.hasPassenger(mc.player) ? null : "gui.rustinventory.boat.hint_sit");
        if (id == null) return;
        Component t = Component.translatable(id, k.getTranslatedKeyMessage());
        int w = e.getWindow().getGuiScaledWidth(), h = e.getWindow().getGuiScaledHeight();
        e.getGuiGraphics().drawCenteredString(mc.font, t, w / 2, h / 2 + 14, 0xFFFFFF);
    }
}
