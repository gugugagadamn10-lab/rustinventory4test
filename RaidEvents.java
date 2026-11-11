package com.rustinv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Raids, part 2 (server): JEG rockets and thrown C4.
 * - Rockets are followed every tick; when one disappears (it exploded) the building pieces near its last position
 *   take rocket damage, the same way the old CustomNPCs script did it.
 * - A thrown C4 from JEG is cancelled and handed back: C4 is only stuck on pieces with left click (BuildSystem).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RaidEvents {
    private static final class Track {
        final Entity e;
        Vec3 last;
        Vec3 prev;

        Track(Entity e) {
            this.e = e;
            this.last = e.position();
            this.prev = this.last;
        }
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();

    private RaidEvents() {
    }

    private static String describe(Entity e) {
        ResourceLocation k = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return (k + "|" + e.getClass().getName()).toLowerCase();
    }

    private static boolean isJeg(Entity e) {
        if (e.getClass().getName().startsWith("net.minecraft")) {
            return false;
        }
        String s = describe(e);
        return s.contains("jeg") || s.contains("migami");
    }

    private static boolean isC4(Entity e) {
        if (!isJeg(e)) {
            return false;
        }
        String s = describe(e);
        return s.contains("charge") || s.contains("c4");
    }

    private static boolean isRocket(Entity e) {
        if (!isJeg(e) || isC4(e)) {
            return false;
        }
        String s = describe(e);
        return s.contains("rocket") || s.contains("missile");
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent ev) {
        Entity e = ev.getEntity();
        if (ev.getLevel().isClientSide || e instanceof BuildPieceEntity || e instanceof C4Entity) {
            return;
        }
        if (isC4(e)) {
            // thrown C4 is switched off: the player gets the item back
            Player best = null;
            double bd = 16.0D;
            for (Player p : ev.getLevel().players()) {
                double d = p.distanceToSqr(e);
                if (d < bd) {
                    bd = d;
                    best = p;
                }
            }
            ev.setCanceled(true);
            if (best != null) {
                Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation("jeg", "explosive_charge"));
                if (it != null) {
                    ItemStack s = new ItemStack(it);
                    if (!best.getInventory().add(s)) {
                        best.drop(s, false);
                    }
                }
                best.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Бросать C4 нельзя: держи C4 и нажми ЛКМ по постройке."), true);
            }
        } else if (isRocket(e)) {
            TRACKS.put(e.getUUID(), new Track(e));
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || TRACKS.isEmpty()) {
            return;
        }
        List<UUID> done = new ArrayList<>();
        for (Map.Entry<UUID, Track> en : TRACKS.entrySet()) {
            Track t = en.getValue();
            if (t.e.isRemoved()) {
                done.add(en.getKey());
                Entity.RemovalReason rr = t.e.getRemovalReason();
                if (rr != null && rr.shouldDestroy()) {
                    explode(t);
                }
            } else {
                t.prev = t.last;
                t.last = t.e.position();
            }
        }
        for (UUID id : done) {
            TRACKS.remove(id);
        }
    }

    /** where the rocket hit: follow its flight line into the first piece, else the closest piece to the last point */
    private static void explode(Track t) {
        Level level = t.e.level();
        Vec3 v = t.last.subtract(t.prev);
        double speed = v.length();
        Vec3 dir = speed > 0.05D ? v.scale(1.0D / speed) : null;
        BuildPieceEntity direct = null;
        Vec3 point = t.last;
        if (dir != null) {
            Vec3 from = t.last.subtract(dir.scale(0.5D));
            Vec3 to = t.last.add(dir.scale(speed * 2.5D + 2.0D));
            double best = Double.MAX_VALUE;
            for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, new AABB(from, to).inflate(1.0D))) {
                var hit = o.getBoundingBox().inflate(0.05D).clip(from, to);
                if (hit.isPresent()) {
                    double d = from.distanceToSqr(hit.get());
                    if (d < best) {
                        best = d;
                        direct = o;
                        // a point in the air in front of the wall, so the splash does not reach through it
                        point = hit.get().subtract(dir.scale(0.3D));
                    }
                }
            }
        }
        if (direct == null && BuildRaid.nearest(level, t.last, 1.5D) == null
                && BuildRaid.nearest(level, t.last, BuildRaid.SPLASH_RADIUS) == null) {
            return;
        }
        BuildRaid.rocket(level, point, direct);
    }
}
