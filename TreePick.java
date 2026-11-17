package com.rustinv;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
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

    @SubscribeEvent
    public static void render(TickEvent.RenderTickEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Entity cam = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        List<TreeEntity> trees = mc.level.getEntitiesOfClass(TreeEntity.class, cam.getBoundingBox().inflate(REACH + 2.0D));
        if (trees.isEmpty()) {
            return;
        }
        if (ev.phase == TickEvent.Phase.END) {
            for (TreeEntity t : trees) {
                t.fixBox();
            }
            return;
        }
        float pt = ev.renderTickTime;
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
