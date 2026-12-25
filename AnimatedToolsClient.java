package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Starts the animations of the animated tools (client only). The names of the methods are unique on purpose: Forge makes
 * the handler class from the simple name of the class, the method and the event, and two equal names clash.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AnimatedToolsClient {
    private static final java.util.Random RNG = new java.util.Random();
    private static boolean holding;

    private AnimatedToolsClient() {
    }

    /** a click of the attack key with the axe: one of the two hits when something is in reach, a miss otherwise */
    @SubscribeEvent
    public static void salvagedAxeClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            return;
        }
        ItemStack st = p.getMainHandItem();
        if (!(st.getItem() instanceof SalvagedAxeItem axe)) {
            return;
        }
        // the axe is still recharging after the last swing: the animation is not started again
        if (p.getAttackStrengthScale(0.0F) < 0.9F) {
            return;
        }
        HitResult h = mc.hitResult;
        boolean hit = h != null && h.getType() != HitResult.Type.MISS;
        axe.playClient(st, hit ? (RNG.nextBoolean() ? "udar" : "udar2") : "miss");
    }

    /** the axe has just been taken into the hand: the draw animation */
    @SubscribeEvent
    public static void salvagedAxeTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        LocalPlayer p = Minecraft.getInstance().player;
        boolean now = p != null && p.getMainHandItem().getItem() instanceof SalvagedAxeItem;
        if (now && !holding) {
            ItemStack st = p.getMainHandItem();
            ((SalvagedAxeItem) st.getItem()).playClient(st, "draw");
        }
        holding = now;
    }
}
