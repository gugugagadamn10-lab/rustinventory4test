package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Shared (client + server) logic of the building plan: where a piece would go, whether it fits and what it costs.
 * The client uses it for the blue / red preview, the server runs it again before really placing anything.
 */
public final class BuildLogic {
    public static final double REACH = 6.0D;
    /** boxes are shrunk by this much for every overlap test, so touching faces are not a collision */
    private static final double EPS = 0.01D;

    private BuildLogic() {
    }

    public static final class Target {
        public final BuildPiece piece;
        public final double cx;
        public final double y;
        public final double cz;
        public final int rot;
        public final List<AABB> boxes;
        /** false: something is in the way */
        public boolean fits;

        Target(BuildPiece piece, double cx, double y, double cz, int rot) {
            this.piece = piece;
            this.cx = cx;
            this.y = y;
            this.cz = cz;
            this.rot = rot;
            this.boxes = piece.boxes(cx, y, cz, rot);
        }
    }

    public static final class Hit {
        public Vec3 pos;
        public Direction face;
        public BuildPieceEntity ent;
    }

    // ------------------------------------------------------------------------------------------ wood

    public static int wood(Player p) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.COAL)) {
                n += s.getCount();
            }
        }
        return n;
    }

    public static boolean free(Player p) {
        return p.getAbilities().instabuild;
    }

    public static boolean affordable(Player p, BuildPiece piece) {
        return free(p) || wood(p) >= piece.cost;
    }

    public static void pay(Player p, BuildPiece piece) {
        if (free(p)) {
            return;
        }
        int left = piece.cost;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.COAL)) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
    }

    // ------------------------------------------------------------------------------------------ aiming

    public static Hit raycast(Level level, Player p, double reach) {
        Vec3 eye = p.getEyePosition(1.0F);
        Vec3 end = eye.add(p.getViewVector(1.0F).scale(reach));
        Hit h = new Hit();
        double best = Double.MAX_VALUE;
        // COLLIDER: grass, flowers and other plants without a collision box are looked through
        BlockHitResult br = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (br.getType() == HitResult.Type.BLOCK) {
            h.pos = br.getLocation();
            h.face = br.getDirection();
            best = eye.distanceToSqr(h.pos);
        }
        for (BuildPieceEntity e : level.getEntitiesOfClass(BuildPieceEntity.class,
                new AABB(eye, end).inflate(1.0D))) {
            AABB b = e.getBoundingBox();
            var hit = b.clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < best) {
                    best = d;
                    h.pos = hit.get();
                    h.ent = e;
                    h.face = faceOf(b, hit.get());
                }
            }
        }
        if (h.pos == null) {
            return null;
        }
        if (best == Double.MAX_VALUE) {
            return null;
        }
        // entity hits have no block information
        if (h.ent != null) {
            return h;
        }
        return h;
    }

    private static Direction faceOf(AABB b, Vec3 v) {
        double e = 1.0E-4D;
        if (Math.abs(v.y - b.maxY) < e) {
            return Direction.UP;
        }
        if (Math.abs(v.y - b.minY) < e) {
            return Direction.DOWN;
        }
        if (Math.abs(v.x - b.minX) < e) {
            return Direction.WEST;
        }
        if (Math.abs(v.x - b.maxX) < e) {
            return Direction.EAST;
        }
        if (Math.abs(v.z - b.minZ) < e) {
            return Direction.NORTH;
        }
        return Direction.SOUTH;
    }

    /** the centre of the 3x3 cell that touches the slab on the side where (hx, hz) lies */
    private static double[] neighbour(double ax, double az, double hx, double hz) {
        double dx = hx - ax;
        double dz = hz - az;
        if (Math.abs(dx) >= Math.abs(dz)) {
            return new double[] {ax + (dx >= 0 ? 3.0D : -3.0D), az};
        }
        return new double[] {ax, az + (dz >= 0 ? 3.0D : -3.0D)};
    }

    /** a slab (foundation / floor) close to the point, other than the one the aim points at */
    private static BuildPieceEntity nearSlab(Level level, double x, double z, double y) {
        BuildPieceEntity best = null;
        double bd = Double.MAX_VALUE;
        for (BuildPieceEntity e : level.getEntitiesOfClass(BuildPieceEntity.class,
                new AABB(x - 5, y - 4, z - 5, x + 5, y + 4, z + 5))) {
            if (!e.isMaster() || e.kind() != BuildPiece.FOUNDATION) {
                continue;
            }
            double dx = Math.abs(x - e.anchorX());
            double dz = Math.abs(z - e.anchorZ());
            double cheb = Math.max(dx, dz);
            if (cheb > 1.5D && cheb <= 4.5D && Math.abs(y - e.anchorY()) <= 1.0D) {
                double d = dx * dx + dz * dz;
                if (d < bd) {
                    bd = d;
                    best = e;
                }
            }
        }
        return best;
    }

    private static int rotFromFacing(Direction d) {
        // stairs rise towards local +z for rot 0: south, west, north, east
        return switch (d) {
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    /** where would this piece go? null: the aim does not point at anything the piece can be attached to */
    public static Target compute(Level level, Player p, BuildPiece piece) {
        Hit h = raycast(level, p, REACH);
        if (h == null) {
            return null;
        }
        BuildPieceEntity e = h.ent;
        double cx;
        double cz;
        double y;
        int rot = 0;
        switch (piece) {
            case FOUNDATION -> {
                if (e != null) {
                    // foundations stand on the ground and only join other foundations (never floors / ceilings)
                    if (e.kind() != BuildPiece.FOUNDATION) {
                        return null;
                    }
                    double[] n = neighbour(e.anchorX(), e.anchorZ(), h.pos.x, h.pos.z);
                    cx = n[0];
                    cz = n[1];
                    y = e.anchorY();
                } else {
                    if (h.face != Direction.UP) {
                        return null;
                    }
                    BuildPieceEntity s = nearSlab(level, h.pos.x, h.pos.z, h.pos.y);
                    if (s != null) {
                        double[] n = neighbour(s.anchorX(), s.anchorZ(), h.pos.x, h.pos.z);
                        cx = n[0];
                        cz = n[1];
                        y = s.anchorY();
                    } else {
                        cx = Math.floor(h.pos.x) + 0.5D;
                        cz = Math.floor(h.pos.z) + 0.5D;
                        y = h.pos.y;
                    }
                }
            }
            case FLOOR -> {
                if (e == null) {
                    return null;
                }
                if (e.kind().isSlab()) {
                    double[] n = neighbour(e.anchorX(), e.anchorZ(), h.pos.x, h.pos.z);
                    cx = n[0];
                    cz = n[1];
                    y = e.anchorY() + (e.kind() == BuildPiece.FOUNDATION ? 1.0D - BuildPiece.FLOOR_T : 0.0D);
                } else if (e.kind().isWall()) {
                    // on top of a wall, on the side the player aims at
                    boolean alongX = (e.rot() & 1) == 0;
                    cx = e.anchorX();
                    cz = e.anchorZ();
                    if (alongX) {
                        cz += (h.pos.z >= e.anchorZ() ? 1.5D : -1.5D);
                    } else {
                        cx += (h.pos.x >= e.anchorX() ? 1.5D : -1.5D);
                    }
                    y = e.anchorY() + e.kind().height();
                } else {
                    return null;
                }
            }
            case WALL, DOORWAY, WINDOW, DOUBLE_DOORWAY, HALF_WALL -> {
                if (e == null) {
                    return null;
                }
                if (e.kind().isSlab()) {
                    double dx = h.pos.x - e.anchorX();
                    double dz = h.pos.z - e.anchorZ();
                    if (Math.abs(dx) >= Math.abs(dz)) {
                        cx = e.anchorX() + (dx >= 0 ? 1.5D : -1.5D);
                        cz = e.anchorZ();
                        rot = 1;
                    } else {
                        cx = e.anchorX();
                        cz = e.anchorZ() + (dz >= 0 ? 1.5D : -1.5D);
                        rot = 0;
                    }
                    y = e.anchorY() + e.kind().slab();
                } else if (e.kind().isWall() && e.kind() != BuildPiece.HALF_WALL && piece != BuildPiece.HALF_WALL) {
                    // walls stack on walls (not on the low wall, and the low wall only stands on a foundation / ceiling)
                    cx = e.anchorX();
                    cz = e.anchorZ();
                    rot = e.rot();
                    y = e.anchorY() + 3.0D;
                } else {
                    return null;
                }
            }
            case STAIRS -> {
                if (e == null || !e.kind().isSlab()) {
                    return null;
                }
                cx = e.anchorX();
                cz = e.anchorZ();
                y = e.anchorY() + e.kind().slab();
                rot = rotFromFacing(p.getDirection());
            }
            default -> {
                return null;
            }
        }
        Target t = new Target(piece, cx, y, cz, rot);
        t.fits = fits(level, t, 0L);
        return t;
    }

    /**
     * the large box: on the top face of a foundation or ceiling plate, snapped to a half block grid of the plate and
     * kept inside it (and off the walls on its edge); the front turns towards the player. null: not aiming at the top of a plate.
     */
    public static Target computeChest(Level level, Player p) {
        return computeStanding(level, p, BuildPiece.CHEST);
    }

    /** the furnace goes where the large box goes */
    public static Target computeFurnace(Level level, Player p) {
        return computeStanding(level, p, BuildPiece.FURNACE);
    }

    private static boolean isStanding(BuildPiece k) {
        return k == BuildPiece.CHEST || k == BuildPiece.FURNACE || k == BuildPiece.SLEEPING_BAG;
    }

    /**
     * the sleeping bag: on a foundation / ceiling plate (like the large box) or flat on a grass block. The long side
     * points the way the player looks. null: not aiming at such a place.
     */
    public static Target computeBag(Level level, Player p) {
        Hit h = raycast(level, p, REACH);
        if (h == null || h.face != Direction.UP) {
            return null;
        }
        if (h.ent != null) {
            return computeStanding(level, p, BuildPiece.SLEEPING_BAG);
        }
        BlockPos bp = BlockPos.containing(h.pos.x, h.pos.y - 0.01D, h.pos.z);
        if (!level.getBlockState(bp).is(Blocks.GRASS_BLOCK)) {
            return null;
        }
        double top = bp.getY() + 1.0D;
        double cx = h.pos.x;
        double cz = h.pos.z;
        double dx = p.getX() - cx;
        double dz = p.getZ() - cz;
        int rot = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? 1 : 3) : (dz > 0 ? 2 : 0);
        Target t = new Target(BuildPiece.SLEEPING_BAG, cx, top, cz, rot);
        t.fits = fits(level, t, 0L) && grounded(level, t);
        return t;
    }

    /** a bag on the ground needs a solid block under all of it (no hanging over an edge) */
    private static boolean grounded(Level level, Target t) {
        AABB b = t.boxes.get(0);
        double[] xs = {b.minX + 0.05D, (b.minX + b.maxX) / 2.0D, b.maxX - 0.05D};
        double[] zs = {b.minZ + 0.05D, (b.minZ + b.maxZ) / 2.0D, b.maxZ - 0.05D};
        for (double x : xs) {
            for (double z : zs) {
                BlockPos bp = BlockPos.containing(x, t.y - 0.5D, z);
                if (!level.getBlockState(bp).isFaceSturdy(level, bp, Direction.UP)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Target computeStanding(Level level, Player p, BuildPiece kind) {
        final boolean bag = kind == BuildPiece.SLEEPING_BAG;
        final double fhx = bag ? BuildPiece.BAG_HX : kind == BuildPiece.FURNACE ? BuildPiece.FURN_HX : BuildPiece.CHEST_HX;
        final double fhz = bag ? BuildPiece.BAG_HZ : kind == BuildPiece.FURNACE ? BuildPiece.FURN_HZ : BuildPiece.CHEST_HZ;
        final double fh = bag ? BuildPiece.BAG_H : kind == BuildPiece.FURNACE ? BuildPiece.FURN_H : BuildPiece.CHEST_H;
        Hit h = raycast(level, p, REACH);
        if (h == null || h.ent == null || !h.ent.kind().isSlab() || h.face != Direction.UP) {
            return null;
        }
        BuildPieceEntity s = h.ent;
        double ax = s.anchorX();
        double az = s.anchorZ();
        double top = s.anchorY() + s.kind().slab();
        double cx = ax + Math.round((h.pos.x - ax) * 2.0D) / 2.0D;
        double cz = az + Math.round((h.pos.z - az) * 2.0D) / 2.0D;
        int rot;
        double dx = p.getX() - cx;
        double dz = p.getZ() - cz;
        if (Math.abs(dx) > Math.abs(dz)) {
            rot = dx > 0 ? 1 : 3;
        } else {
            rot = dz > 0 ? 2 : 0;
        }
        boolean alongX = (rot & 1) == 0;
        double hx = alongX ? fhx : fhz;
        double hz = alongX ? fhz : fhx;
        cx = Math.max(ax - 1.4D + hx, Math.min(ax + 1.4D - hx, cx));
        cz = Math.max(az - 1.4D + hz, Math.min(az + 1.4D - hz, cz));
        // next to another box: slide until the two stand flush (no gap, no overlap)
        for (int it = 0; it < 4; it++) {
            AABB nb = new AABB(cx - hx, top, cz - hz, cx + hx, top + fh, cz + hz);
            boolean moved = false;
            for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, nb.inflate(3.0D))) {
                if (!isStanding(o.kind()) || !o.getBoundingBox().intersects(nb.deflate(0.005D))) {
                    continue;
                }
                AABB ob = o.getBoundingBox();
                double[] push = {ob.maxX + hx - cx, ob.minX - hx - cx, ob.maxZ + hz - cz, ob.minZ - hz - cz};
                int best = 0;
                for (int i = 1; i < 4; i++) {
                    if (Math.abs(push[i]) < Math.abs(push[best])) {
                        best = i;
                    }
                }
                if (best < 2) {
                    cx += push[best];
                } else {
                    cz += push[best];
                }
                moved = true;
                break;
            }
            if (!moved) {
                break;
            }
        }
        cx = Math.max(ax - 1.4D + hx, Math.min(ax + 1.4D - hx, cx));
        cz = Math.max(az - 1.4D + hz, Math.min(az + 1.4D - hz, cz));
        Target t = new Target(kind, cx, top, cz, rot);
        t.fits = fits(level, t, 0L);
        return t;
    }

    /** the direction (x, z) a piece with this rotation faces: local +x */
    public static int[] facing(int rot) {
        return switch (rot & 3) {
            case 1 -> new int[] {0, 1};
            case 2 -> new int[] {-1, 0};
            case 3 -> new int[] {0, -1};
            default -> new int[] {1, 0};
        };
    }

    /**
     * the wall ladder: flat on a side face of a wall, doorway post or foundation. Snapped to the half block grid
     * along the wall and to whole blocks in height. null: not aiming at a side of such a piece.
     */
    public static Target computeLadder(Level level, Player p) {
        Hit h = raycast(level, p, REACH);
        if (h == null || h.ent == null || h.face == null || h.face.getAxis().isVertical()) {
            return null;
        }
        BuildPieceEntity s = h.ent;
        if (!(s.kind().isWall() || s.kind() == BuildPiece.FOUNDATION)) {
            return null;
        }
        AABB b = s.getBoundingBox();
        int nx = h.face.getStepX();
        int nz = h.face.getStepZ();
        double off = BuildPiece.LADDER_HT + BuildPiece.LADDER_GAP
                + (s.kind() == BuildPiece.FOUNDATION ? 0.1D : 0.0D);
        double hw = BuildPiece.LADDER_HW;
        double cx;
        double cz;
        int rot;
        if (nx != 0) {
            if (b.maxZ - b.minZ < 2 * hw) {
                return null;
            }
            cz = s.anchorZ() + Math.round((h.pos.z - s.anchorZ()) * 2.0D) / 2.0D;
            cz = Math.max(b.minZ + hw, Math.min(b.maxZ - hw, cz));
            cx = (nx > 0 ? b.maxX : b.minX) + nx * off;
            rot = nx > 0 ? 0 : 2;
        } else {
            if (b.maxX - b.minX < 2 * hw) {
                return null;
            }
            cx = s.anchorX() + Math.round((h.pos.x - s.anchorX()) * 2.0D) / 2.0D;
            cx = Math.max(b.minX + hw, Math.min(b.maxX - hw, cx));
            cz = (nz > 0 ? b.maxZ : b.minZ) + nz * off;
            rot = nz > 0 ? 1 : 3;
        }
        double y0 = b.minY + Math.floor(h.pos.y - b.minY);
        y0 = Math.max(b.minY, Math.min(y0, Math.max(b.minY, b.maxY - 2.0D)));
        Target t = new Target(BuildPiece.LADDER, cx, y0, cz, rot);
        t.fits = fits(level, t, 0L);
        return t;
    }

    public static Target target(BuildPiece piece, double cx, double y, double cz, int rot) {
        return new Target(piece, cx, y, cz, rot);
    }

    // ------------------------------------------------------------------------------------------ collisions

    /**
     * Does the piece fit? A solid block in the way stops it; plants and other blocks without a collision box
     * (grass, flowers, ferns, snow layer...) are ignored - and are never replaced either.
     * ignoreGroup: pieces of this group do not count (used when a piece is rotated in place).
     */
    public static boolean fits(Level level, Target t, long ignoreGroup) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            ZoneRegistry zr = ZoneRegistry.get(sl.getServer());
            String dim = sl.dimension().location().toString();
            for (AABB zb : t.boxes) {
                if (zr.noBuildOverlaps(dim, zb)) {
                    return false;
                }
            }
        }
        for (AABB raw : t.boxes) {
            AABB b = raw.deflate(EPS);
            int x0 = (int) Math.floor(b.minX);
            int y0 = (int) Math.floor(b.minY);
            int z0 = (int) Math.floor(b.minZ);
            int x1 = (int) Math.floor(b.maxX);
            int y1 = (int) Math.floor(b.maxY);
            int z1 = (int) Math.floor(b.maxZ);
            BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    for (int z = z0; z <= z1; z++) {
                        mp.set(x, y, z);
                        BlockState st = level.getBlockState(mp);
                        if (st.isAir()) {
                            continue;
                        }
                        if (!st.getFluidState().isEmpty()) {
                            return false;
                        }
                        var shape = st.getCollisionShape(level, mp);
                        if (shape.isEmpty()) {
                            continue;
                        }
                        if (Shapes.joinIsNotEmpty(shape.move(x, y, z), Shapes.create(b), BooleanOp.AND)) {
                            return false;
                        }
                    }
                }
            }
            if (!level.getEntitiesOfClass(LivingEntity.class, b).isEmpty()) {
                return false;
            }
        }
        // other pieces
        AABB all = new AABB(t.cx - 5, t.y - 1, t.cz - 5, t.cx + 5, t.y + 5, t.cz + 5);
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, all)) {
            if (ignoreGroup != 0L && o.group() == ignoreGroup) {
                continue;
            }
            boolean bothWalls = o.kind().isWall() && t.piece.isWall();
            if (bothWalls) {
                // walls may cross at corners; only an identical wall is a collision
                if (Math.abs(o.anchorX() - t.cx) < 0.01D && Math.abs(o.anchorY() - t.y) < 0.01D
                        && Math.abs(o.anchorZ() - t.cz) < 0.01D) {
                    return false;
                }
                continue;
            }
            for (AABB raw : t.boxes) {
                if (o.getBoundingBox().intersects(raw.deflate(EPS))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------ placing

    public static long spawn(Level level, BuildPiece piece, double cx, double y, double cz, int rot,
            java.util.UUID owner) {
        return spawn(level, piece, cx, y, cz, rot, owner, 0, -1.0F);
    }

    /** hp < 0: full health of the tier */
    public static long spawn(Level level, BuildPiece piece, double cx, double y, double cz, int rot,
            java.util.UUID owner, int tier, float hp) {
        long group = level.random.nextLong() | 1L;
        List<AABB> boxes = piece.boxes(cx, y, cz, rot);
        for (int i = 0; i < boxes.size(); i++) {
            BuildPieceEntity e = BuildSystem.PIECE.get().create(level);
            if (e == null) {
                continue;
            }
            e.setup(piece, rot, i == 0, boxes.get(i), cx, y, cz, group, owner);
            e.setTierHp(tier, hp < 0 ? BuildPieceEntity.maxHp(piece, tier) : hp);
            level.addFreshEntity(e);
        }
        return group;
    }

    /** every box of the piece that contains the clicked one */
    public static List<BuildPieceEntity> groupOf(Level level, BuildPieceEntity any) {
        List<BuildPieceEntity> out = new ArrayList<>();
        AABB area = new AABB(any.anchorX() - 4, any.anchorY() - 1, any.anchorZ() - 4, any.anchorX() + 4,
                any.anchorY() + 5, any.anchorZ() + 4);
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, area)) {
            if (o.group() == any.group()) {
                out.add(o);
            }
        }
        return out;
    }

    /** the world boxes of every box of the piece the entity belongs to (for the aim highlight) */
    public static List<AABB> groupBoxes(Level level, BuildPieceEntity any) {
        List<AABB> out = new ArrayList<>();
        for (BuildPieceEntity o : groupOf(level, any)) {
            out.add(o.getBoundingBox());
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------ plan item data

    public static BuildPiece selected(ItemStack plan) {
        int i = plan.hasTag() ? plan.getTag().getInt("Piece") : 0;
        return BuildPiece.byPlan(i);
    }

    // ------------------------------------------------------------------------------------------ doors

    /** the door standing in this doorway (null: none) */
    public static BuildPieceEntity doorIn(Level level, BuildPieceEntity doorway) {
        AABB area = new AABB(doorway.anchorX() - 2, doorway.anchorY() - 1, doorway.anchorZ() - 2,
                doorway.anchorX() + 2, doorway.anchorY() + 4, doorway.anchorZ() + 2);
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class, area)) {
            if (o.kind().isDoor() && Math.abs(o.anchorX() - doorway.anchorX()) < 0.01D
                    && Math.abs(o.anchorY() - doorway.anchorY()) < 0.01D
                    && Math.abs(o.anchorZ() - doorway.anchorZ()) < 0.01D) {
                return o;
            }
        }
        return null;
    }
}
