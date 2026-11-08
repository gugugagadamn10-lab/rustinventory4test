package com.rustinv;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * No knockback from explosions and projectiles (bullets, arrows, rockets, thrown things).
 * Damage is unchanged; melee knockback stays vanilla.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NoKnockback {
    /** Entity -> game tick in which it was hit by a projectile / explosion. */
    private static final Map<LivingEntity, Long> MARK = new WeakHashMap<>();
    private static Field radiusField;

    private NoKnockback() {
    }

    private static void mark(LivingEntity e) {
        synchronized (MARK) {
            MARK.put(e, e.level().getGameTime());
        }
    }

    private static boolean marked(LivingEntity e) {
        synchronized (MARK) {
            Long t = MARK.get(e);
            return t != null && t.longValue() == e.level().getGameTime();
        }
    }

    /** Hit by a projectile / explosion: remember it, the vanilla knockback call comes right after in the same tick. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide) {
            return;
        }
        DamageSource src = e.getSource();
        Entity direct = src.getDirectEntity();
        boolean ranged = src.is(DamageTypeTags.IS_PROJECTILE) || src.is(DamageTypeTags.IS_EXPLOSION)
                || direct instanceof Projectile || (direct != null && !(direct instanceof LivingEntity));
        if (ranged) {
            mark(target);
        }
    }

    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent e) {
        if (marked(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    private static float radius(Explosion ex) {
        try {
            if (radiusField == null) {
                // Explosion has exactly one float instance field: the radius (works with any mappings)
                for (Field f : Explosion.class.getDeclaredFields()) {
                    if (f.getType() == float.class && !Modifier.isStatic(f.getModifiers())) {
                        f.setAccessible(true);
                        radiusField = f;
                        break;
                    }
                }
            }
            return radiusField == null ? 0.0F : radiusField.getFloat(ex);
        } catch (Throwable t) {
            return 0.0F;
        }
    }

    /**
     * Vanilla pushes living entities inside the explosion loop together with the damage. We take living entities out of
     * that loop and deal exactly the same damage ourselves, just without the push.
     */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        Level level = e.getLevel();
        if (level.isClientSide) {
            return;
        }
        Explosion ex = e.getExplosion();
        float r = radius(ex);
        if (r <= 0.0F) {
            return;
        }
        float diameter = r * 2.0F;
        Vec3 c = ex.getPosition();
        List<LivingEntity> hit = new ArrayList<>();
        Iterator<Entity> it = e.getAffectedEntities().iterator();
        while (it.hasNext()) {
            Entity en = it.next();
            if (en instanceof LivingEntity le && !en.ignoreExplosion()) {
                it.remove();
                hit.add(le);
            }
        }
        for (LivingEntity le : hit) {
            double dist = Math.sqrt(le.distanceToSqr(c)) / (double) diameter;
            if (dist > 1.0D) {
                continue;
            }
            double dx = le.getX() - c.x;
            double dy = le.getEyeY() - c.y;
            double dz = le.getZ() - c.z;
            if (Math.sqrt(dx * dx + dy * dy + dz * dz) == 0.0D) {
                continue;
            }
            double seen = (double) Explosion.getSeenPercent(c, le);
            double impact = (1.0D - dist) * seen;
            mark(le);
            le.hurt(ex.getDamageSource(), (float) ((int) ((impact * impact + impact) / 2.0D * 7.0D * (double) diameter + 1.0D)));
        }
    }
}
