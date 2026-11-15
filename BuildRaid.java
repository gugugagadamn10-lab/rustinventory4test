package com.rustinv;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Raid damage to building pieces (the logic of the old CustomNPCs script, moved into the mod).
 * Hit points: wood 250, stone 500, metal 1000 (see BuildPieceEntity.maxHp). Rockets 125 (splash 50 %), C4 250,
 * explosive rounds about 1 / 67 (wood), 1 / 126 (stone), 1 / 256 (metal) of the piece. Damage is forgotten after
 * 10 minutes without a hit. Players within 120 blocks get a chat message.
 */
public final class BuildRaid {
    public static final long RESET_MS = 10L * 60L * 1000L;
    public static final double NOTIFY_RANGE = 120.0D;
    public static final float ROCKET = 125.0F;
    public static final float C4 = 250.0F;
    public static final float BEAN = 35.0F;
    public static final float BEAN_SATCHEL = 62.0F;
    public static final double SPLASH_RADIUS = 3.0D;
    public static final float SPLASH_FACTOR_ROCKET = 0.5F;

    private BuildRaid() {
    }

    public static float bulletDamage(int tier) {
        return tier <= 0 ? 250.0F / 67.0F : (tier == 1 ? 500.0F / 126.0F : 1000.0F / 256.0F);
    }

    /** the same share of the piece's own hit points (the door has 250 even though it is metal) */
    public static float bulletDamage(BuildPieceEntity p) {
        int t = p.tier();
        return p.maxHp() / (t <= 0 ? 67.0F : (t == 1 ? 126.0F : 256.0F));
    }

    public static String tierName(int tier) {
        return tier <= 0 ? "Дерево" : (tier == 1 ? "Камень" : "Металл");
    }

    /**
     * Damage one piece (all boxes of its group share the hit points).
     * quiet: no sound / particles (splash). chat: tell the players nearby.
     */
    public static void damage(Level level, BuildPieceEntity any, float amount, String weapon, boolean quiet,
            boolean chat) {
        if (level.isClientSide) {
            return;
        }
        List<BuildPieceEntity> group = BuildLogic.groupOf(level, any);
        BuildPieceEntity m = any;
        for (BuildPieceEntity g : group) {
            if (g.isMaster()) {
                m = g;
                break;
            }
        }
        long now = System.currentTimeMillis();
        int tier = m.tier();
        float max = m.maxHp();
        float hp = m.hp();
        if (m.lastHit() != 0L && now - m.lastHit() > RESET_MS) {
            hp = max;
        }
        float before = hp;
        hp -= amount;
        Vec3 c = m.getBoundingBox().getCenter();
        String name = m.kind().isDoor() ? m.kind().fallback()
                : m.kind().fallback() + " (" + tierName(tier).toLowerCase() + ")";
        if (hp <= 0.0F) {
            if (m.kind() == BuildPiece.DOORWAY) {
                BuildPieceEntity door = BuildLogic.doorIn(level, m);
                if (door != null) {
                    door.discard();
                }
            }
            for (BuildPieceEntity g : group) {
                g.discard();
            }
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 20, 0.8D, 0.8D, 0.8D, 0.05D);
                sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 2, 0.5D, 0.5D, 0.5D, 0.0D);
            }
            level.playSound(null, c.x, c.y, c.z, BuildSounds.fall(tier), SoundSource.BLOCKS, 4.0F, 1.0F);
            notifyNear(level, c, "§c[Рейд (" + weapon + ")] " + name + " уничтожена!");
            BuildStability.check(level, c);
            return;
        }
        for (BuildPieceEntity g : group) {
            g.setTierHp(tier, hp);
            g.setLastHit(now);
        }
        if (!quiet) {
            SoundEvent s = tier <= 0 ? SoundEvents.WOOD_HIT : (tier == 1 ? SoundEvents.DEEPSLATE_HIT
                    : SoundEvents.NETHERITE_BLOCK_HIT);
            level.playSound(null, c.x, c.y, c.z, s, SoundSource.BLOCKS, 1.5F, 0.6F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, c.x, c.y, c.z, 8, 0.3D, 0.3D, 0.3D, 0.02D);
            }
        }
        if (false && chat) {
            notifyNear(level, c, "§e[Рейд (" + weapon + ")] " + name + " повреждена! Осталось HP: "
                    + (int) Math.ceil(hp) + "/" + (int) max + (amount < 1.0F ? "" : " §8(-" + Math.round(amount) + ", было "
                    + Math.round(Math.min(before, max)) + ")"));
        }
    }

    public static void notifyNear(Level level, Vec3 c, String text) {
        for (Player p : level.players()) {
            if (p.position().distanceToSqr(c) <= NOTIFY_RANGE * NOTIFY_RANGE) {
                p.sendSystemMessage(Component.literal(text));
            }
        }
    }

    private static double distance(AABB b, Vec3 c) {
        double dx = Math.max(Math.max(b.minX - c.x, 0.0D), c.x - b.maxX);
        double dy = Math.max(Math.max(b.minY - c.y, 0.0D), c.y - b.maxY);
        double dz = Math.max(Math.max(b.minZ - c.z, 0.0D), c.z - b.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** the piece closest to the point, at most maxDist away (null: none) */
    public static BuildPieceEntity nearest(Level level, Vec3 c, double maxDist) {
        BuildPieceEntity best = null;
        double bd = maxDist;
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, new AABB(c, c).inflate(maxDist + 1.0D))) {
            double d = distance(o.getBoundingBox(), c);
            if (d <= bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    /** splash: pieces near the point get a part of the damage (foundations do not) */
    public static void splash(Level level, Vec3 c, BuildPieceEntity direct, float amount, String weapon) {
        Set<Long> seen = new HashSet<>();
        if (direct != null) {
            seen.add(direct.group());
        }
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class,
                new AABB(c, c).inflate(SPLASH_RADIUS + 1.0D))) {
            if (o.kind() == BuildPiece.FOUNDATION || seen.contains(o.group())) {
                continue;
            }
            if (distance(o.getBoundingBox(), c) <= SPLASH_RADIUS) {
                seen.add(o.group());
                damage(level, o, amount, weapon + ", сплеш", true, true);
            }
        }
    }

    /** a rocket exploded at pos (direct: the piece it flew into, may be null) */
    public static void rocket(Level level, Vec3 pos, BuildPieceEntity direct) {
        ExplosionFx.boom(level, pos.x, pos.y, pos.z, 1.0F);
        BuildPieceEntity d = direct != null ? direct : nearest(level, pos, 1.5D);
        if (d != null) {
            damage(level, d, ROCKET, "Ракета", false, true);
        }
        splash(level, pos, d, ROCKET * SPLASH_FACTOR_ROCKET, "Ракета");
    }

    /** an explosive round went off at pos */
    public static void bullet(Level level, Vec3 pos) {
        BuildPieceEntity d = nearest(level, pos, 0.8D);
        if (d != null) {
            damage(level, d, bulletDamage(d), "Разрывной патрон", false, level.random.nextFloat() < 0.25F);
        }
    }

    /** an explosive round went off on this piece */
    public static void bulletOn(Level level, BuildPieceEntity piece) {
        damage(level, piece, bulletDamage(piece), "Разрывной патрон", false, level.random.nextFloat() < 0.25F);
    }

    public static void c4(Level level, BuildPieceEntity piece) {
        damage(level, piece, C4, "C4", false, false);
    }

    /** a stuck-on charge went off: 0 = C4, 1 = bean grenade, 2 = satchel of bean grenades */
    public static void charge(Level level, BuildPieceEntity piece, int kind) {
        if (kind == 1) {
            damage(level, piece, BEAN, "Бобовая граната", false, false);
        } else if (kind == 2) {
            damage(level, piece, BEAN_SATCHEL, "Связка бобовых гранат", false, false);
        } else {
            c4(level, piece);
        }
    }
}
