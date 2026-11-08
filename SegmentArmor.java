package com.rustinv;

import java.util.OptionalDouble;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Per-segment armor: the hit lands on the head, body or legs (by the hit height) and only the armor worn on that
 * segment counts. Hits without a place (explosions, fire, ...) use the weighted average of all segments.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SegmentArmor {
    public static final float W_HEAD = 0.2F;
    public static final float W_BODY = 0.5F;
    public static final float W_LEGS = 0.3F;

    private SegmentArmor() {
    }

    /** Average protection shown when no segment is selected. */
    public static float average(Player p) {
        return W_HEAD * WearManager.segmentArmor(p, WearSlot.Segment.HEAD)
                + W_BODY * WearManager.segmentArmor(p, WearSlot.Segment.BODY)
                + W_LEGS * WearManager.segmentArmor(p, WearSlot.Segment.LEGS);
    }

    private static WearSlot.Segment byHeight(AABB box, double y) {
        double rel = (y - box.minY) / Math.max(0.1D, box.maxY - box.minY);
        if (rel >= 0.78D) {
            return WearSlot.Segment.HEAD;
        }
        if (rel < 0.40D) {
            return WearSlot.Segment.LEGS;
        }
        return WearSlot.Segment.BODY;
    }

    private static OptionalDouble hitY(AABB box, Vec3 from, Vec3 to) {
        java.util.Optional<Vec3> r = box.inflate(0.1D).clip(from, to);
        return r.isPresent() ? OptionalDouble.of(r.get().y) : OptionalDouble.empty();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        DamageSource src = e.getSource();
        if (src.is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;
        }
        AABB box = sp.getBoundingBox();
        Entity direct = src.getDirectEntity();
        Entity attacker = src.getEntity();
        OptionalDouble y = OptionalDouble.empty();
        if (!src.is(DamageTypeTags.IS_EXPLOSION)) {
            if (direct instanceof Projectile || (direct != null && direct != attacker)) {
                Vec3 from = new Vec3(direct.xOld, direct.yOld, direct.zOld);
                Vec3 to = direct.position().add(direct.getDeltaMovement());
                y = hitY(box, from, to);
                if (y.isEmpty()) {
                    y = OptionalDouble.of(direct.getY());
                }
            } else if (attacker instanceof LivingEntity la) {
                Vec3 from = la.getEyePosition();
                y = hitY(box, from, from.add(la.getLookAngle().scale(8.0D)));
            }
        }
        float armor;
        if (y.isPresent()) {
            armor = WearManager.segmentArmor(sp, byHeight(box, y.getAsDouble()));
        } else {
            armor = average(sp);
        }
        if (armor > 0.0F) {
            e.setAmount(CombatRules.getDamageAfterAbsorb(e.getAmount(), armor, 0.0F));
        }
    }
}
