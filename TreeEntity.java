package com.rustinv;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.minecraftforge.network.NetworkHooks;

/**
 * A tree of the pack. It is an entity (not blocks): a trunk the players can chop, a crown that is only drawn.
 * Every hit with a tool gives wood; hitting the marker (the X) gives double. When the tree is out of hit points it falls
 * away from the player, lies for a while, disappears and grows back later.
 */
public class TreeEntity extends Entity {
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ROT = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SLOT = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HP = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> FALL_START = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> FALL_YAW = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MARK_Y = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.FLOAT);
    /** the X: a fixed spot on the trunk (relative to the tree position), changes only after a hit */
    private static final EntityDataAccessor<Float> MARK_X = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MARK_Z = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> MARK_FACE = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.INT);
    /** game time of the last hit, -1 = nobody has hit the tree yet (no X until then) */
    private static final EntityDataAccessor<Long> HIT_TIME = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> ACTIVE = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.BOOLEAN);

    /** ticks the tree needs to fall, and ticks it then lies on the ground */
    public static final int FALL_TICKS = 40;
    public static final int LIE_TICKS = 200;
    private static final int HIT_GAP = 6;
    /** the crash of tree_fall.ogg is about 0.6 s after its start: it starts this many ticks before the landing */
    private static final int FALL_SOUND_LEAD = 12;
    /** how close to the X (blocks) a hit has to be for the double wood */
    private static final double MARK_REACH = 0.5D;
    /** the four sides of the trunk: 0 = +X, 1 = -X, 2 = +Z, 3 = -Z (outward normals) */
    public static final int[] NX = {1, -1, 0, 0};
    public static final int[] NZ = {0, 0, 1, -1};

    /** false while the super constructor runs (entity data is not defined yet at that point) */
    private boolean ready;
    private boolean landed;
    /** the blocks of the tree stand in the world */
    private boolean placed;
    private java.util.Map<Long, Integer> cellMap;
    private long lastHit;
    /** client: colour of every palette entry (biome tint), filled by the renderer */
    public int[] tintRgb;

    public TreeEntity(EntityType<? extends TreeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.ready = true;
    }

    /** server side: make this a tree of the given kind */
    public void init(int variant, int rot, int slot) {
        this.entityData.set(VARIANT, variant);
        this.entityData.set(ROT, rot & 3);
        this.entityData.set(SLOT, slot);
        TreeTypes.Type t = this.type();
        this.entityData.set(HP, t == null ? 100.0F : t.hp());
        this.entityData.set(ACTIVE, slot < TreeSystem.density);
        this.cellMap = null;
    }

    public boolean isPlaced() {
        return this.placed;
    }

    public void setPlaced(boolean v) {
        this.placed = v;
    }

    /** world position (long) of every block of the tree -> palette index; the same on the server and on the clients */
    public synchronized java.util.Map<Long, Integer> cells() {
        if (this.cellMap == null) {
            java.util.Map<Long, Integer> m = new java.util.HashMap<>();
            TreeTypes.Type t = this.type();
            if (t != null) {
                int by = (int) Math.floor(this.getY() + 0.5D);
                for (TreeTypes.Type.Cell c : t.cellsOf(this.rot())) {
                    m.put(BlockPos.asLong((int) Math.floor(this.getX() + c.ox() + 0.5D), by + c.y(),
                            (int) Math.floor(this.getZ() + c.oz() + 0.5D)), c.pal());
                }
            }
            this.cellMap = m;
        }
        return this.cellMap;
    }

    public boolean owns(BlockPos p) {
        return this.cells().containsKey(p.asLong());
    }

    /** a block of the tree that is not a leaf (the logs, stairs, slabs ...: hitting it chops the tree) */
    public boolean ownsSolid(BlockPos p) {
        Integer pal = this.cells().get(p.asLong());
        TreeTypes.Type t = this.type();
        return pal != null && t != null && !t.isLeaf(pal);
    }


    @Override
    protected void defineSynchedData() {
        this.entityData.define(VARIANT, 0);
        this.entityData.define(ROT, 0);
        this.entityData.define(SLOT, 0);
        this.entityData.define(HP, 100.0F);
        this.entityData.define(FALL_START, -1L);
        this.entityData.define(FALL_YAW, 0.0F);
        this.entityData.define(MARK_Y, 1.5F);
        this.entityData.define(MARK_X, 0.0F);
        this.entityData.define(MARK_Z, 0.0F);
        this.entityData.define(MARK_FACE, 0);
        this.entityData.define(HIT_TIME, -1L);
        this.entityData.define(ACTIVE, true);
    }

    public int variant() {
        return this.entityData.get(VARIANT);
    }

    public int rot() {
        return this.entityData.get(ROT);
    }

    public int slot() {
        return this.entityData.get(SLOT);
    }

    public float markY() {
        return this.entityData.get(MARK_Y);
    }

    public int markFace() {
        return this.entityData.get(MARK_FACE);
    }

    public long hitTime() {
        return this.entityData.get(HIT_TIME);
    }

    /** world position of the X (the same on the server and on every client) */
    public Vec3 markPos() {
        return new Vec3(this.getX() + this.entityData.get(MARK_X), this.getY() + this.markY(),
                this.getZ() + this.entityData.get(MARK_Z));
    }

    /** the side of the trunk that faces the point (0 = +X, 1 = -X, 2 = +Z, 3 = -Z) */
    private int faceToward(double px, double pz) {
        double dx = px - this.getX();
        double dz = pz - this.getZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0.0D ? 0 : 1;
        }
        return dz >= 0.0D ? 2 : 3;
    }

    /**
     * The X jumps to a new flat spot of the trunk on the given side, away from the last hit. The spot is found with rays
     * against the real logs, so the whole picture lies on wood.
     */
    private void rollMark(int face, Vec3 avoid) {
        TreeTypes.Type t = this.type();
        if (t == null) {
            return;
        }
        AABB lb = t.logBounds(this.rot());
        boolean alongX = face < 2;
        double lo = alongX ? lb.minZ : lb.minX;
        double hi = alongX ? lb.maxZ : lb.maxX;
        double ext = (alongX ? Math.max(Math.abs(lb.minX), Math.abs(lb.maxX)) : Math.max(Math.abs(lb.minZ),
                Math.abs(lb.maxZ))) + 1.5D;
        double dir = (face == 0 || face == 2) ? -1.0D : 1.0D; // ray goes toward the trunk
        double start = -dir * ext;
        double oldY = this.markY();
        double bestScore = -1.0D;
        double bx = 0.0D;
        double by = 0.0D;
        double bz = 0.0D;
        for (int i = 0; i < 60; i++) {
            boolean strict = i < 40;
            double lat = lo + 0.3D + this.random.nextDouble() * Math.max(0.0D, hi - lo - 0.6D);
            double y = t.markMin() + this.random.nextDouble() * (t.markMax() - t.markMin());
            Vec3 c = this.surface(t, alongX, start, dir, lat, y);
            if (c == null) {
                continue;
            }
            boolean flat = true;
            if (strict) {
                double d = alongX ? c.x : c.z;
                for (int k = 0; k < 4 && flat; k++) {
                    double l2 = lat + ((k & 1) == 0 ? -0.27D : 0.27D);
                    double y2 = y + ((k & 2) == 0 ? -0.27D : 0.27D);
                    Vec3 e = this.surface(t, alongX, start, dir, l2, y2);
                    flat = e != null && Math.abs((alongX ? e.x : e.z) - d) < 0.02D;
                }
            }
            if (!flat) {
                continue;
            }
            double far = Math.min(1.0D, new Vec3(this.getX() + c.x, this.getY() + c.y, this.getZ() + c.z)
                    .distanceTo(avoid) / 0.8D);
            double score = far + (Math.abs(y - oldY) >= 0.6D ? 0.3D : 0.0D) + (strict ? 1.0D : 0.0D);
            if (score > bestScore) {
                bestScore = score;
                bx = c.x;
                by = c.y;
                bz = c.z;
            }
            if (strict && far >= 1.0D) {
                break;
            }
        }
        if (bestScore < 0.0D) {
            return; // keep the old spot
        }
        double off = 0.03D;
        this.entityData.set(MARK_X, (float) (bx + (face == 0 ? off : face == 1 ? -off : 0.0D)));
        this.entityData.set(MARK_Z, (float) (bz + (face == 2 ? off : face == 3 ? -off : 0.0D)));
        this.entityData.set(MARK_Y, (float) by);
        this.entityData.set(MARK_FACE, face);
    }

    /** where a ray along the given axis, at lateral position lat and height y, enters the logs (relative to the tree) */
    private Vec3 surface(TreeTypes.Type t, boolean alongX, double start, double dir, double lat, double y) {
        Vec3 from = alongX ? new Vec3(start, y, lat) : new Vec3(lat, y, start);
        Vec3 to = alongX ? new Vec3(-start, y, lat) : new Vec3(lat, y, -start);
        return t.rayLogs(this.rot(), from, to);
    }

    public long fallStart() {
        return this.entityData.get(FALL_START);
    }

    public float fallYaw() {
        return this.entityData.get(FALL_YAW);
    }

    public boolean standing() {
        return this.entityData.get(FALL_START) < 0L;
    }

    /** false = hidden by the density setting */
    public boolean isTreeActive() {
        return this.entityData.get(ACTIVE);
    }

    public TreeTypes.Type type() {
        return TreeTypes.get(this.variant());
    }

    private float randomMark(float avoid) {
        TreeTypes.Type t = this.type();
        float lo = t == null ? 0.6F : t.markMin();
        float hi = t == null ? 2.5F : t.markMax();
        float v = lo;
        for (int i = 0; i < 6; i++) {
            v = lo + this.random.nextFloat() * (hi - lo);
            if (Math.abs(v - avoid) >= 0.6F) {
                break;
            }
        }
        return v;
    }

    /** the tree is made of real blocks now: the entity only keeps the state and the X, it has no body of its own */
    public void fixBox() {
    }

    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);
        this.cellMap = null;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        this.cellMap = null;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        TreeTypes.Type t = this.type();
        double r = t == null ? 8.0D : t.reach();
        return new AABB(this.getX() - r, this.getY() - 2.0D, this.getZ() - r, this.getX() + r, this.getY() + r,
                this.getZ() + r);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 112.0D * 112.0D;
    }

    @Override
    public void tick() {
        // no super.tick(): the tree never moves
        if (this.level().isClientSide) {
            return;
        }
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        if (this.fallStart() >= 0L) {
            this.discard(); // a tree of the old version that was falling
            return;
        }
        long now = sl.getGameTime();
        if ((now + this.getId()) % 40L == 0L) {
            boolean want = this.slot() < TreeSystem.density;
            if (want != this.isTreeActive()) {
                this.entityData.set(ACTIVE, want);
            }
            if (want && !this.placed) {
                this.placed = TreeSystem.placeTree(sl, this);
            } else if (!want && this.placed) {
                TreeSystem.removeTree(sl, this, false);
                this.placed = false;
            } else if (this.placed && TreeSystem.baseGone(sl, this)) {
                // the trunk was destroyed (explosion, an operator): the tree is gone, it grows back somewhere
                TreeSystem.removeTree(sl, this, false);
                TreeSystem.addPending(this);
                this.discard();
            }
        }
    }

    // ------------------------------------------------------------------------------------------ chopping
    /** server side: one hit with a tool. Returns true when the hit was used. */
    public boolean chop(ServerPlayer p, TreeSystem.ToolStat tool) {
        if (!this.standing() || !this.isTreeActive() || !(this.level() instanceof ServerLevel sl)) {
            return false;
        }
        long now = sl.getGameTime();
        if (TreeSystem.onCooldown(p, tool)) {
            return true;
        }
        if (now - this.lastHit < (tool.cooldown() > 0 ? HIT_GAP : 2)) {
            return true;
        }
        this.lastHit = now;
        TreeSystem.startCooldown(p, tool);
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(8.0D));
        TreeTypes.Type t = this.type();
        Vec3 pos = this.position();
        Vec3 rel = t == null ? null : t.rayLogs(this.rot(), eye.subtract(pos), end.subtract(pos));
        Vec3 hit = rel != null ? rel.add(pos) : this.getBoundingBox().clip(eye, end).orElse(new Vec3(this.getX(),
                this.getY() + 1.5D, this.getZ()));
        // a hit close to the X gives double wood (the X appears after the first hit)
        Vec3 mp = this.markPos();
        int face = this.markFace();
        boolean bonus = this.hitTime() >= 0L && hit.distanceTo(mp) <= MARK_REACH;
        float hp = this.entityData.get(HP) - tool.damage();
        boolean fell = hp <= 0.0F;
        int wood = Math.round(tool.yield() * (bonus ? 2.0F : 1.0F)) + (fell ? tool.yield() : 0);
        this.entityData.set(HP, Math.max(0.0F, hp));
        CraftRecipes.give(p, Items.COAL, wood);

        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()), hit.x,
                hit.y, hit.z, 10, 0.12D, 0.12D, 0.12D, 0.05D);
        double top = t == null ? 5.0D : Math.min(t.h, t.trunkH + 4.0D);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()),
                this.getX(), this.getY() + top, this.getZ(), 8, 1.2D, 0.6D, 1.2D, 0.02D);
        sl.playSound(null, hit.x, hit.y, hit.z, TreeSystem.TREE_HIT.get(), SoundSource.BLOCKS, 1.0F,
                0.92F + this.random.nextFloat() * 0.16F);
        if (bonus) {
            // the X bursts into small red pieces
            double ox = mp.x + NX[face] * 0.05D;
            double oz = mp.z + NZ[face] * 0.05D;
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.78F, 0.04F, 0.04F), 1.1F), ox, mp.y, oz, 22, 0.14D,
                    0.14D, 0.14D, 0.03D);
            sl.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.2F, 0.12F), 0.7F), ox, mp.y, oz, 10, 0.2D,
                    0.2D, 0.2D, 0.06D);
        }
        // after every hit the X jumps to a new place, on the side of the player (then it stays there)
        this.rollMark(this.faceToward(p.getX(), p.getZ()), hit);
        this.entityData.set(HIT_TIME, now);
        if (fell) {
            this.fell(p);
        }
        return true;
    }

    private void fell(ServerPlayer p) {
        if (this.level() instanceof ServerLevel sl) {
            // no animation: the blocks vanish in a cloud of particles
            this.level().playSound(null, this.getX(), this.getY() + 1.5D, this.getZ(), TreeSystem.TREE_FALL.get(),
                    SoundSource.BLOCKS, 4.0F, 1.0F);
            TreeSystem.removeTree(sl, this, true);
            this.placed = false;
        }
        TreeSystem.addPending(this);
        this.discard();
    }

    /** the creak and crash of the falling tree, heard where it lands */
    private void playFallSound() {
        TreeTypes.Type t = this.type();
        double len = t == null ? 6.0D : Math.max(3.0D, t.h * 0.75D);
        double rad = Math.toRadians(this.fallYaw());
        this.level().playSound(null, this.getX() + Math.cos(rad) * len * 0.6D, this.getY() + 1.0D,
                this.getZ() + Math.sin(rad) * len * 0.6D, TreeSystem.TREE_FALL.get(), SoundSource.BLOCKS, 3.0F, 1.0F);
    }

    private void land() {
        this.landed = true;
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        TreeTypes.Type t = this.type();
        double len = t == null ? 6.0D : Math.max(3.0D, t.h * 0.75D);
        double rad = Math.toRadians(this.fallYaw());
        double x = this.getX() + Math.cos(rad) * len;
        double z = this.getZ() + Math.sin(rad) * len;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()), x,
                this.getY() + 0.6D, z, 40, 1.5D, 0.5D, 1.5D, 0.1D);
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, this.getY() + 0.3D, z, 4, 0.8D, 0.1D, 0.8D, 0.01D);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (this.level().isClientSide || !(src.getEntity() instanceof ServerPlayer p)
                || src.getDirectEntity() != src.getEntity()) {
            return false;
        }
        TreeSystem.ToolStat st = TreeSystem.toolOf(p.getMainHandItem());
        return st != null && this.chop(p, st);
    }

    // ------------------------------------------------------------------------------------------ misc
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.entityData.set(VARIANT, t.getInt("Variant"));
        this.entityData.set(ROT, t.getInt("Rot"));
        this.entityData.set(SLOT, t.getInt("Slot"));
        this.entityData.set(HP, t.contains("Hp") ? t.getFloat("Hp") : 100.0F);
        this.entityData.set(FALL_START, t.contains("FallStart") ? t.getLong("FallStart") : -1L);
        this.entityData.set(FALL_YAW, t.getFloat("FallYaw"));
        this.entityData.set(MARK_Y, t.contains("Mark") ? t.getFloat("Mark") : 1.5F);
        this.entityData.set(MARK_X, t.getFloat("MarkX"));
        this.entityData.set(MARK_Z, t.getFloat("MarkZ"));
        this.entityData.set(MARK_FACE, t.getInt("MarkFace"));
        this.entityData.set(HIT_TIME, t.contains("HitTime") ? t.getLong("HitTime") : -1L);
        this.landed = t.getBoolean("Landed");
        this.placed = t.getBoolean("Placed");
        this.entityData.set(ACTIVE, this.slot() < TreeSystem.density);
        this.cellMap = null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Variant", this.variant());
        t.putInt("Rot", this.rot());
        t.putInt("Slot", this.slot());
        t.putFloat("Hp", this.entityData.get(HP));
        t.putLong("FallStart", this.fallStart());
        t.putFloat("FallYaw", this.fallYaw());
        t.putFloat("Mark", this.markY());
        t.putFloat("MarkX", this.entityData.get(MARK_X));
        t.putFloat("MarkZ", this.entityData.get(MARK_Z));
        t.putInt("MarkFace", this.markFace());
        t.putLong("HitTime", this.hitTime());
        t.putBoolean("Landed", this.landed);
        t.putBoolean("Placed", this.placed);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
