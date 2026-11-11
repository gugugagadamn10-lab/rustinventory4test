package com.rustinv;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Jump rules: a player jumps 1.5 blocks high (vanilla is about 1.25) and after a jump cannot jump again for 1.5 seconds.
 * LivingJumpEvent runs on both the client (prediction) and the server, each side keeps its own timestamp.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class JumpRules {
    /** upward speed that gives a 1.5 block jump (vanilla 0.42 gives 1.25; 0.485 lifts about 1.6, enough for a block plus a slab) */
    private static final double JUMP_SPEED = 0.485D;
    private static final long COOLDOWN_TICKS = 30L;
    private static final String KEY = "ri_last_jump";

    private JumpRules() {
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent e) {
        if (!(e.getEntity() instanceof Player p)) {
            return;
        }
        long now = p.level().getGameTime();
        long last = p.getPersistentData().contains(KEY) ? p.getPersistentData().getLong(KEY) : -100000L;
        Vec3 m = p.getDeltaMovement();
        if (now - last < COOLDOWN_TICKS && now >= last) {
            // still cooling down: undo the jump (and the sprint boost that comes with it)
            double bx = 0.0D;
            double bz = 0.0D;
            if (p.isSprinting()) {
                float yaw = p.getYRot() * ((float) Math.PI / 180.0F);
                bx = -Math.sin(yaw) * 0.2D;
                bz = Math.cos(yaw) * 0.2D;
            }
            p.setDeltaMovement(m.x - bx, 0.0D, m.z - bz);
            return;
        }
        p.getPersistentData().putLong(KEY, now);
        double boost = p.hasEffect(MobEffects.JUMP) ? 0.1D * (p.getEffect(MobEffects.JUMP).getAmplifier() + 1) : 0.0D;
        p.setDeltaMovement(m.x, JUMP_SPEED + boost, m.z);
    }
}
