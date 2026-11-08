package com.rustinv;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Per-segment armor (head / body / legs).
 *
 * 1. On every hit the struck segment is resolved (projectile impact height, melee ray, otherwise
 *    a weighted random roll).
 * 2. Only the armor of that segment is applied: the player's ARMOR attribute is set to the segment
 *    value inside LivingHurtEvent, i.e. BEFORE vanilla's armor absorption runs.
 * 3. Between hits the attribute shows the expected armor (hit-chance weighted average) so the
 *    existing HUD armor bar keeps working.
 *
 * Works with any ArmorItem: vanilla armor is mapped by type (boots count as legs).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID)
public final class SegmentArmor {
    private static final UUID SEGMENT_ID = UUID.fromString("5d0c7a52-3b1e-4f6b-9a21-7c4e8d1f0a93");
    /** Vanilla armor caps at 20 (80% reduction). */
    public static final int MAX_SEGMENT_ARMOR = 20;
    private static final double RAY_REACH = 6.0D;

    private SegmentArmor() {
    }

    /** Sum of armor of everything worn on the given segment (all 8 clothing slots), capped at 20. */
    public static int armorOf(Player player, ArmorSegment segment) {
        int sum = 0;
        for (WearSlot slot : WearSlot.values()) {
            ItemStack stack = WearManager.worn(player, slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)) {
                continue;
            }
            if (ArmorSegment.of(stack) == segment) {
                sum += armor.getDefense();
            }
        }
        return Math.min(MAX_SEGMENT_ARMOR, sum);
    }

    /** Expected armor weighted by the chance to be hit in each segment (shown on the HUD). */
    public static double expectedArmor(Player player) {
        double total = 0.0D;
        for (ArmorSegment s : ArmorSegment.values()) {
            total += armorOf(player, s) * s.weight;
        }
        return total;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;
        }
        ArmorSegment hit = resolveHit(player, source);
        applyArmor(player, armorOf(player, hit));
        // vanilla applies armor right after this event; put the display value back afterwards
        if (player.getServer() != null) {
            player.getServer().execute(() -> refresh(player));
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END
                && event.player instanceof ServerPlayer player
                && player.tickCount % 5 == 0) {
            refresh(player);
        }
    }

    private static void refresh(ServerPlayer player) {
        applyArmor(player, expectedArmor(player));
    }

    private static ArmorSegment resolveHit(ServerPlayer player, DamageSource source) {
        double y = Double.NaN;
        Entity direct = source.getDirectEntity();
        if (direct != null && !(direct instanceof LivingEntity)) {
            // arrow, bullet, thrown item...: height of the projectile at impact
            y = direct.getY();
        } else if (direct instanceof LivingEntity attacker) {
            // melee: where the attacker's look ray enters the player's hitbox
            Vec3 eye = attacker.getEyePosition();
            Vec3 end = eye.add(attacker.getLookAngle().scale(RAY_REACH));
            Optional<Vec3> hitPos = player.getBoundingBox().clip(eye, end);
            if (hitPos.isPresent()) {
                y = hitPos.get().y;
            }
        }
        if (Double.isNaN(y)) {
            return ArmorSegment.random(player.getRandom());
        }
        double fraction = (y - player.getY()) / Math.max(0.1D, player.getBbHeight());
        return ArmorSegment.fromHeight(fraction);
    }

    /**
     * Makes the player's final ARMOR attribute equal to {@code target}, whatever else contributes to it
     * (vanilla armor, WearManager's extra-slot modifier, other mods).
     */
    private static void applyArmor(ServerPlayer player, double target) {
        AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
        if (armor == null) {
            return;
        }
        AttributeModifier old = armor.getModifier(SEGMENT_ID);
        double others = armor.getValue() - (old == null ? 0.0D : old.getAmount());
        double amount = target - others;
        if (old != null && old.getAmount() == amount) {
            return;
        }
        if (old != null) {
            armor.removeModifier(SEGMENT_ID);
        }
        if (amount != 0.0D) {
            armor.addTransientModifier(new AttributeModifier(
                    SEGMENT_ID, "rustinv_segment_armor", amount, AttributeModifier.Operation.ADDITION));
        }
    }
}
