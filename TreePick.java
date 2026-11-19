package com.rustinv;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.InputEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client: the crosshair finds an entity by its bounding box, and a tree has only one (narrow) box. For the time of a frame
 * every tree near the player gets a tiny box around the log the player looks at (or none), so the hitbox follows the
 * model exactly.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TreePick {
    private static final double REACH = 7.0D;

    private TreePick() {
    }

    /**
     * Left click: the crosshair did not pick the tree (the ray went through a stair / slab / trapdoor of its foot and the
     * block behind it was chosen). Test the exact shapes ourselves and attack the tree when it is nearer than the block.
     */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gameMode == null || mc.screen != null) {
            return;
        }
        if (mc.hitResult instanceof EntityHitResult eh && !(eh.getEntity() instanceof TreeEntity)) {
            return;
        }
        if (mc.hitResult instanceof EntityHitResult eh && eh.getEntity() instanceof TreeEntity) {
            return;
        }
        Entity cam = mc.player;
        float pt = 1.0F;
        Vec3 eye = cam.getEyePosition(pt);
        Vec3 end = eye.add(cam.getViewVector(pt).scale(4.5D));
        double limit = 4.5D * 4.5D;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            limit = mc.hitResult.getLocation().distanceToSqr(eye);
        }
        TreeEntity best = null;
        double bd = limit;
        for (TreeEntity t : near(mc, cam)) {
            TreeTypes.Type ty = t.type();
            if (ty == null || !t.standing() || !t.isTreeActive()) {
                continue;
            }
            Vec3 pos = t.position();
            Vec3 hit = ty.rayLogs(t.rot(), eye.subtract(pos), end.subtract(pos));
            if (hit != null) {
                double d = hit.add(pos).distanceToSqr(eye);
                if (d < bd) {
                    bd = d;
                    best = t;
                }
            }
        }
        if (best != null) {
            mc.gameMode.attack(mc.player, best);
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            e.setSwingSuccessful(true);
            e.setCanceled(true);
        }
    }

    /** the proxy boxes must not exist while the client ticks (movement collides with the real trunk box) */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (ev.phase == TickEvent.Phase.START) {
            restore(mc);
        } else {
            apply(mc, 1.0F);
        }
    }

    private static List<TreeEntity> near(Minecraft mc, Entity cam) {
        return mc.level.getEntitiesOfClass(TreeEntity.class, cam.getBoundingBox().inflate(REACH + 2.0D));
    }

    private static void restore(Minecraft mc) {
        Entity cam = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        for (TreeEntity t : near(mc, cam)) {
            t.fixBox();
        }
    }

    @SubscribeEvent
    public static void render(TickEvent.RenderTickEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (ev.phase == TickEvent.Phase.END) {
            restore(mc);
            return;
        }
        apply(mc, ev.renderTickTime);
    }

    private static void apply(Minecraft mc, float pt) {
        Entity cam = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        List<TreeEntity> trees = near(mc, cam);
        if (trees.isEmpty()) {
            return;
        }
        Vec3 eye = cam.getEyePosition(pt);
        Vec3 end = eye.add(cam.getViewVector(pt).scale(REACH));
        for (TreeEntity t : trees) {
            TreeTypes.Type ty = t.type();
            if (ty == null || !t.standing() || !t.isTreeActive()) {
                continue;
            }
            Vec3 pos = t.position();
            Vec3 hit = ty.rayLogs(t.rot(), eye.subtract(pos), end.subtract(pos));
            if (hit == null) {
                t.setBoundingBox(new AABB(pos.x, pos.y - 500.0D, pos.z, pos.x + 0.01D, pos.y - 499.99D, pos.z + 0.01D));
            } else {
                Vec3 w = hit.add(pos);
                t.setBoundingBox(new AABB(w.x - 0.06D, w.y - 0.06D, w.z - 0.06D, w.x + 0.06D, w.y + 0.06D,
                        w.z + 0.06D));
            }
        }
    }
}
