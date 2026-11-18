package com.rustinv;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;

/**
 * Tweaks of Just Enough Guns (through reflection, the mod is optional here):
 * - JEG widens the box of every entity by 0.3 blocks for bullets (growBoundingBoxAmount). The pieces of a building are
 * entities, so the frames of a doorway were 0.3 thicker on every side and bullets hit them: set to 0.
 * - the explosion of a rocket gets its own sound.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class JegTweaks {
    private JegTweaks() {
    }

    private static boolean guardRegistered;

    /**
     * A bullet is a point: it hits a piece of a building only if its path really crosses the box of the piece (the pieces
     * of a doorway are separate boxes and the opening between them is free). JEG may widen the boxes (a second test with
     * a grown box); a hit that is not on the exact box is cancelled, so the bullet flies on through the opening.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static synchronized void registerGuard() {
        if (guardRegistered) {
            return;
        }
        try {
            Class<?> evc = Class.forName("ttv.migami.jeg.event.GunProjectileHitEvent");
            java.lang.reflect.Method getRay = evc.getMethod("getRayTrace");
            java.lang.reflect.Method getProj = evc.getMethod("getProjectile");
            java.util.function.Consumer<net.minecraftforge.eventbus.api.Event> handler = ev -> {
                try {
                    Object ray = getRay.invoke(ev);
                    if (!(ray instanceof net.minecraft.world.phys.EntityHitResult er)
                            || !(er.getEntity() instanceof BuildPieceEntity piece)) {
                        return;
                    }
                    net.minecraft.world.entity.Entity proj = (net.minecraft.world.entity.Entity) getProj.invoke(ev);
                    net.minecraft.world.phys.Vec3 from = proj.position();
                    net.minecraft.world.phys.Vec3 to = from.add(proj.getDeltaMovement());
                    net.minecraft.world.phys.AABB box = piece.getBoundingBox().inflate(0.003D);
                    if (!box.contains(from) && box.clip(from, to).isEmpty()) {
                        ev.setCanceled(true);
                    }
                } catch (Throwable ex) {
                    // never break the shot
                }
            };
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    net.minecraftforge.eventbus.api.EventPriority.HIGHEST, false, (Class) evc, (java.util.function.Consumer) handler);
            guardRegistered = true;
        } catch (Throwable ex) {
            LogManager.getLogger().warn("rustinventory: cannot hook JEG bullet hits: " + ex);
        }
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent e) {
        registerGuard();
        try {
            Class<?> cfg = Class.forName("ttv.migami.jeg.Config");
            Object common = cfg.getField("COMMON").get(null);
            Object gameplay = common.getClass().getField("gameplay").get(common);
            Object v = gameplay.getClass().getField("growBoundingBoxAmount").get(gameplay);
            if (v instanceof ForgeConfigSpec.DoubleValue d && d.get() > 0.0D) {
                d.set(0.0D);
                LogManager.getLogger().info("rustinventory: JEG growBoundingBoxAmount set to 0");
            }
        } catch (Throwable ex) {
            LogManager.getLogger().warn("rustinventory: cannot change growBoundingBoxAmount: " + ex);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Start e) {
        if (e.getLevel().isClientSide || e.getExplosion().getDirectSourceEntity() == null) {
            return;
        }
        if (e.getExplosion().getDirectSourceEntity().getClass().getName().endsWith("RocketEntity")) {
            net.minecraft.world.phys.Vec3 p = e.getExplosion().getPosition();
            ExplosionFx.rocketSound(e.getLevel(), p.x, p.y, p.z);
        }
    }
}
