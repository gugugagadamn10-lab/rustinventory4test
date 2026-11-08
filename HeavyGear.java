package com.rustinv;

import java.util.UUID;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Heavy bulletproof set movement rules (runs on both sides so the client prediction matches the server):
 *  - heavy chestplate OR heavy leggings: no sprinting
 *  - heavy chestplate AND heavy leggings: also a strong slowdown
 *  - heavy helmet: a small slowdown
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HeavyGear {
    private static final UUID SLOW_ID = UUID.fromString("c1a0f6a2-6b0d-4c1e-9d9b-52a1f3d70b01");
    private static final UUID NOSPRINT_ID = UUID.fromString("c1a0f6a2-6b0d-4c1e-9d9b-52a1f3d70b02");
    /** vanilla sprint boost is +30% (multiply total): this cancels it exactly */
    private static final double CANCEL_SPRINT = 1.0D / 1.3D - 1.0D;
    public static final double HELMET_SLOW = 0.06D;
    public static final double FULL_SLOW = 0.30D;

    private HeavyGear() {
    }

    public static boolean helmet(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).getItem() == RustArmorItems.HEAVY_HELMET.get();
    }

    public static boolean chest(Player p) {
        return p.getItemBySlot(EquipmentSlot.CHEST).getItem() == RustArmorItems.HEAVY_CHESTPLATE.get();
    }

    public static boolean legs(Player p) {
        return p.getItemBySlot(EquipmentSlot.LEGS).getItem() == RustArmorItems.HEAVY_LEGGINGS.get();
    }

    private static void set(AttributeInstance inst, UUID id, String name, double amount, boolean on) {
        AttributeModifier cur = inst.getModifier(id);
        if (!on) {
            if (cur != null) {
                inst.removeModifier(id);
            }
            return;
        }
        if (cur != null && Math.abs(cur.getAmount() - amount) < 1.0E-6D) {
            return;
        }
        if (cur != null) {
            inst.removeModifier(id);
        }
        inst.addTransientModifier(new AttributeModifier(id, name, amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        Player p = e.player;
        AttributeInstance inst = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst == null) {
            return;
        }
        boolean h = helmet(p);
        boolean c = chest(p);
        boolean l = legs(p);
        double slow = (h ? HELMET_SLOW : 0.0D) + (c && l ? FULL_SLOW : 0.0D);
        set(inst, SLOW_ID, "Rust heavy armor slowdown", -slow, slow > 0.0D);
        boolean noSprint = c || l;
        if (noSprint && p.isSprinting()) {
            if (!p.level().isClientSide) {
                p.setSprinting(false);
            }
        }
        // client keeps its own sprint flag while the key is held: cancel the boost so it has no effect
        set(inst, NOSPRINT_ID, "Rust heavy armor no sprint", CANCEL_SPRINT, noSprint && p.isSprinting());
    }
}
