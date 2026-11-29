package com.rustinv;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Straw pieces (tier -1, 10 hit points) can be broken with anything: a fist, a sword, a pickaxe. Every hit takes the
 * attack damage of the item in the hand off the piece (a weak, not charged swing does less).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class StrawSystem {
    private StrawSystem() {
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        if (!(e.getTarget() instanceof BuildPieceEntity piece) || piece.tier() >= 0 || piece.kind().isDoor()
                || e.getEntity().level().isClientSide) {
            return;
        }
        e.setCanceled(true);
        Player p = e.getEntity();
        float scale = p.getAttackStrengthScale(0.5F);
        float dmg = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.2F + scale * scale * 0.8F);
        p.resetAttackStrengthTicker();
        BuildRaid.damage(p.level(), piece, Math.max(0.5F, dmg), "инструмент", false, false);
    }
}
