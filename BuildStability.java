package com.rustinv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Stability. A wall (or doorway) with no foundation / ceiling plate under it falls, a ceiling plate with no wall under
 * it (and no stable ceiling or foundation next to it) falls, stairs without a plate under them fall.
 * Everything is recomputed from the foundations (the only pieces that stand on the ground) after something is
 * destroyed or demolished, so a whole house collapses at once when its base is removed.
 */
public final class BuildStability {
    private static final double TOL = 0.06D;
    private static final double RADIUS = 64.0D;
    private static final double COLLAPSE_RADIUS = 48.0D;

    private BuildStability() {
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < TOL;
    }

    private static boolean supports(BuildPieceEntity s, BuildPieceEntity w) {
        // s: slab, w: wall / doorway / stairs standing on it (centre on the slab, walls on its edge)
        return near(s.anchorY() + s.kind().slab(), w.anchorY()) && Math.abs(w.anchorX() - s.anchorX()) <= 1.7D
                && Math.abs(w.anchorZ() - s.anchorZ()) <= 1.7D;
    }

    private static boolean carries(BuildPieceEntity w, BuildPieceEntity f) {
        // w: wall / doorway, f: ceiling plate on top of it (wall centre is on the plate's edge)
        return near(w.anchorY() + w.kind().height(), f.anchorY()) && Math.abs(w.anchorX() - f.anchorX()) <= 1.7D
                && Math.abs(w.anchorZ() - f.anchorZ()) <= 1.7D;
    }

    private static boolean beside(BuildPieceEntity n, BuildPieceEntity f) {
        double dx = Math.abs(n.anchorX() - f.anchorX());
        double dz = Math.abs(n.anchorZ() - f.anchorZ());
        boolean adjacent = (near(dx, 3.0D) && dz < TOL) || (near(dz, 3.0D) && dx < TOL);
        if (!adjacent) {
            return false;
        }
        double top = n.kind() == BuildPiece.FOUNDATION ? n.anchorY() + 1.0D - BuildPiece.FLOOR_T : n.anchorY();
        return near(top, f.anchorY());
    }

    /** look for pieces without support around the point and drop them */
    public static void check(Level level, Vec3 center) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        Map<Long, BuildPieceEntity> masters = new HashMap<>();
        Map<Long, List<BuildPieceEntity>> groups = new HashMap<>();
        AABB area = new AABB(center, center).inflate(RADIUS);
        List<BuildPieceEntity> chests = new ArrayList<>();
        for (BuildPieceEntity e : level.getEntitiesOfClass(BuildPieceEntity.class, area)) {
            if (e.kind() == BuildPiece.CHEST || e.kind() == BuildPiece.LADDER || e.kind() == BuildPiece.FURNACE
                    || e.kind() == BuildPiece.SLEEPING_BAG) {
                chests.add(e);
                continue;
            }
            if (e.kind().isDoor()) {
                continue;
            }
            groups.computeIfAbsent(e.group(), k -> new ArrayList<>()).add(e);
            if (e.isMaster()) {
                masters.put(e.group(), e);
            }
        }
        List<BuildPieceEntity> all = new ArrayList<>(masters.values());
        Set<Long> stable = new HashSet<>();
        for (BuildPieceEntity p : all) {
            if (p.kind() == BuildPiece.FOUNDATION) {
                stable.add(p.group());
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (BuildPieceEntity p : all) {
                if (stable.contains(p.group())) {
                    continue;
                }
                boolean ok = false;
                for (BuildPieceEntity q : all) {
                    if (q == p || !stable.contains(q.group())) {
                        continue;
                    }
                    BuildPiece pk = p.kind();
                    BuildPiece qk = q.kind();
                    if (pk.isWall() || pk == BuildPiece.STAIRS) {
                        if (qk.isSlab() && supports(q, p)) {
                            ok = true;
                        } else if (pk.isWall() && qk.isWall() && near(q.anchorX(), p.anchorX())
                                && near(q.anchorZ(), p.anchorZ()) && near(q.anchorY() + q.kind().height(), p.anchorY())
                                && q.kind() != BuildPiece.HALF_WALL && pk != BuildPiece.HALF_WALL) {
                            ok = true;
                        }
                    } else if (pk == BuildPiece.FLOOR) {
                        if (qk.isWall() && carries(q, p)) {
                            ok = true;
                        } else if (qk.isSlab() && beside(q, p)) {
                            ok = true;
                        }
                    }
                    if (ok) {
                        break;
                    }
                }
                if (ok) {
                    stable.add(p.group());
                    changed = true;
                }
            }
        }
        for (BuildPieceEntity p : all) {
            if (stable.contains(p.group()) || p.position().distanceTo(center) > COLLAPSE_RADIUS) {
                continue;
            }
            Vec3 c = p.getBoundingBox().getCenter();
            if (p.kind() == BuildPiece.DOORWAY) {
                BuildPieceEntity door = BuildLogic.doorIn(level, p);
                if (door != null) {
                    door.discard();
                }
            }
            for (BuildPieceEntity g : groups.get(p.group())) {
                g.discard();
            }
            sl.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 20, 0.8D, 0.8D, 0.8D, 0.05D);
            level.playSound(null, c.x, c.y, c.z, BuildSounds.fall(p.tier()), SoundSource.BLOCKS, 4.0F, 1.0F);
            BuildRaid.notifyNear(level, c, "§c[Обвал] " + p.kind().fallback() + " рухнула: нет опоры.");
        }
        // large boxes need a stable foundation / ceiling plate under them (their items drop)
        for (BuildPieceEntity ch : chests) {
            if (ch.position().distanceTo(center) > COLLAPSE_RADIUS || ch.isRemoved()) {
                continue;
            }
            boolean ok = false;
            if (ch.kind() == BuildPiece.LADDER) {
                // a ladder hangs on a standing wall / foundation behind it
                int[] n = BuildLogic.facing(ch.rot());
                Vec3 pt = new Vec3(ch.getX() - n[0] * 0.18D, ch.getY() + 0.5D, ch.getZ() - n[1] * 0.18D);
                for (BuildPieceEntity s : all) {
                    if ((s.kind().isWall() || s.kind() == BuildPiece.FOUNDATION) && stable.contains(s.group())
                            && !s.isRemoved() && s.getBoundingBox().inflate(0.12D).contains(pt)) {
                        ok = true;
                        break;
                    }
                }
            }
            for (BuildPieceEntity s : all) {
                if ((ch.kind() == BuildPiece.CHEST || ch.kind() == BuildPiece.FURNACE
                        || ch.kind() == BuildPiece.SLEEPING_BAG) && s.kind().isSlab() && stable.contains(s.group()) && !s.isRemoved()
                        && near(s.anchorY() + s.kind().slab(), ch.getY())
                        && Math.abs(ch.getX() - s.anchorX()) <= 1.6D && Math.abs(ch.getZ() - s.anchorZ()) <= 1.6D) {
                    ok = true;
                    break;
                }
            }
            if (!ok && ch.kind() == BuildPiece.SLEEPING_BAG) {
                // a bag on the ground stays while the block under it is there
                net.minecraft.core.BlockPos gp = net.minecraft.core.BlockPos.containing(ch.getX(), ch.getY() - 0.05D, ch.getZ());
                ok = level.getBlockState(gp).isFaceSturdy(level, gp, net.minecraft.core.Direction.UP);
            }
            if (!ok) {
                Vec3 c = ch.getBoundingBox().getCenter();
                ch.discard();
                sl.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 10, 0.5D, 0.3D, 0.5D, 0.03D);
                level.playSound(null, c.x, c.y, c.z, BuildSounds.fall(0), SoundSource.BLOCKS, 2.0F, 1.0F);
            }
        }
    }
}
