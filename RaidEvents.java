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
 * Raids, part 2 (server): JEG bullets, rockets and thrown C4.
 * - Every JEG projectile is followed every tick and its flight line is tested against the building pieces (they are
 *   entities, so JEG's own collision let shots fly through them). A shot that crosses a piece stops there: a rocket
 *   explodes (rocket damage + splash), an explosive round detonates, a plain bullet is simply stopped.
 * - A thrown C4 from JEG is cancelled and handed back: C4 is only stuck on pieces with left click (BuildSystem).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RaidEvents {
    private static final class Track {
        final Entity e;
        final boolean rocket;
        /** position at the end of the previous tick */
        Vec3 last;

        Track(Entity e, boolean rocket) {
            this.e = e;
            this.rocket = rocket;
            this.last = e.position();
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

    private static final String PROJECTILE_CLASS = "ttv.migami.jeg.entity.projectile.ProjectileEntity";
    private static final Map<Class<?>, Boolean> IS_PROJECTILE = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean isProjectile(Entity e) {
        return IS_PROJECTILE.computeIfAbsent(e.getClass(), k -> {
            for (Class<?> x = k; x != null; x = x.getSuperclass()) {
                if (x.getName().equals(PROJECTILE_CLASS)) {
                    return true;
                }
            }
            return false;
        });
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
        } else if (isProjectile(e) || isRocket(e)) {
            TRACKS.put(e.getUUID(), new Track(e, isRocket(e)));
        }
    }

    private static final class Cross {
        BuildPieceEntity piece;
        Vec3 point;
    }

    /** the first building piece the segment from -> to goes through (null: none) */
    private static Cross sweep(Level level, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1.0E-6D) {
            return null;
        }
        Cross best = null;
        double bd = Double.MAX_VALUE;
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, new AABB(from, to).inflate(1.0D))) {
            // exact box: no margin, so a shot through an empty doorway / open door is never stopped by air
            if (o.kind() == BuildPiece.LADDER) {
                continue; // shots fly through the rungs
            }
            var hit = o.getBoundingBox().clip(from, to);
            if (hit.isPresent() && o.windowHit(hit.get())) {
                continue; // the open window of an MVK door lets shots through
            }
            if (hit.isPresent()) {
                double d = from.distanceToSqr(hit.get());
                if (d < bd) {
                    bd = d;
                    best = new Cross();
                    best.piece = o;
                    best.point = hit.get();
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || TRACKS.isEmpty()) {
            return;
        }
        List<UUID> done = new ArrayList<>();
        for (Map.Entry<UUID, Track> en : TRACKS.entrySet()) {
            Track t = en.getValue();
            Level level = t.e.level();
            Vec3 cur = t.e.position();
            boolean removed = t.e.isRemoved();
            Cross c = sweep(level, t.last, cur);
            Vec3 dir = cur.subtract(t.last);
            dir = dir.lengthSqr() > 1.0E-6D ? dir.normalize() : null;
            Vec3 point = c == null ? null : (dir == null ? c.point : c.point.subtract(dir.scale(0.3D)));
            if (t.rocket) {
                if (!removed && c != null) {
                    // the rocket would have flown through the piece: it explodes on its surface
                    t.e.discard();
                    level.explode(null, point.x, point.y, point.z, 2.5F, Level.ExplosionInteraction.NONE);
                    BuildRaid.rocket(level, point, c.piece);
                    done.add(en.getKey());
                    continue;
                }
                if (removed) {
                    done.add(en.getKey());
                    Entity.RemovalReason rr = t.e.getRemovalReason();
                    if (rr != null && rr.shouldDestroy()) {
                        explode(t, c, point);
                    }
                    continue;
                }
            } else if (c != null) {
                boolean explosive = t.e.getPersistentData().getBoolean(ExplosiveAmmo.FLAG);
                if (!removed || explosive) {
                    if (explosive) {
                        t.e.getPersistentData().remove(ExplosiveAmmo.FLAG);
                        ExplosiveAmmo.detonate(t.e, point);
                        BuildRaid.bulletOn(level, c.piece);
                    }
                    if (!removed) {
                        t.e.discard();
                    }
                }
                done.add(en.getKey());
                continue;
            }
            if (removed) {
                done.add(en.getKey());
            } else {
                t.last = cur;
            }
        }
        for (UUID id : done) {
            TRACKS.remove(id);
        }
    }

    /** a rocket that JEG itself removed: first the piece it crossed, else the closest piece to where it ended */
    private static void explode(Track t, Cross crossed, Vec3 point) {
        Level level = t.e.level();
        if (crossed != null) {
            BuildRaid.rocket(level, point, crossed.piece);
            return;
        }
        Vec3 end = t.e.position();
        Vec3 v = end.subtract(t.last);
        double speed = v.length();
        Vec3 dir = speed > 0.05D ? v.scale(1.0D / speed) : null;
        BuildPieceEntity direct = null;
        Vec3 p = end;
        if (dir != null) {
            Vec3 from = end.subtract(dir.scale(0.5D));
            Vec3 to = end.add(dir.scale(speed * 2.5D + 2.0D));
            Cross c = sweep(level, from, to);
            if (c != null) {
                direct = c.piece;
                p = c.point.subtract(dir.scale(0.3D));
            }
        }
        if (direct == null && BuildRaid.nearest(level, end, BuildRaid.SPLASH_RADIUS) == null) {
            return;
        }
        BuildRaid.rocket(level, p, direct);
    }
}
