package com.rustinv;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Swimming: holding sprint in the water must not make the player much faster. Sprint-swimming is brought back down to
 * almost the normal swimming speed (only a little faster).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID)
public final class SwimLimit {
    /**
     * Share of the horizontal speed kept every tick while sprint-swimming. Vanilla sprint-swimming settles at about
     * 2.5 times the normal swimming speed; 0.905 brings that down to about 1.1 times. Higher = faster.
     */
    private static final double KEEP = 0.905D;

    private SwimLimit() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        Player p = e.player;
        if (!p.isSprinting() || !p.isInWater() || p.getAbilities().flying || p.isPassenger()
                || !(p.isSwimming() || p.isUnderWater())) {
            return;
        }
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x * KEEP, v.y, v.z * KEEP);
    }
}
