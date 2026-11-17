package com.rustinv;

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
    /** which spot of every side of the trunk holds the X (changes after every hit) */
    private static final EntityDataAccessor<Integer> MARK_SEED = SynchedEntityData.defineId(TreeEntity.class,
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
        this.entityData.set(MARK_Y, this.randomMark(-10.0F));
        this.entityData.set(MARK_SEED, this.random.nextInt());
        this.entityData.set(ACTIVE, slot < TreeSystem.density);
        this.fixBox();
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
        this.entityData.define(MARK_SEED, 0);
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

    public int markSeed() {
        return this.entityData.get(MARK_SEED);
    }

    public long hitTime() {
        return this.entityData.get(HIT_TIME);
    }

    /** world position of the X on the given side of the trunk (the same maths runs on the server and the client) */
    public Vec3 markPos(int face) {
        return this.markPosFor(face, this.markSeed(), this.markY());
    }

    private Vec3 markPosFor(int face, int seed, float markY) {
        AABB b = this.getBoundingBox();
        double cx = (b.minX + b.maxX) / 2.0D;
        double cz = (b.minZ + b.maxZ) / 2.0D;
        long h = seed * 0x9E3779B97F4A7C15L + (face + 1) * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xD6E8FEB86659FD93L;
        h ^= h >>> 29;
        double r = ((h >>> 8) & 0xFFFFL) / 65535.0D * 2.0D - 1.0D;
        double y = this.getY() + markY;
        double inset = 0.03D;
        if (face < 2) {
            double range = Math.max(0.0D, (b.maxZ - b.minZ) / 2.0D - 0.3D);
            return new Vec3(face == 0 ? b.maxX - inset : b.minX + inset, y, cz + r * range);
        }
        double range = Math.max(0.0D, (b.maxX - b.minX) / 2.0D - 0.3D);
        return new Vec3(cx + r * range, y, face == 2 ? b.maxZ - inset : b.minZ + inset);
    }

    /** the side of the trunk a point on its surface lies on */
    private int faceOf(Vec3 p) {
        AABB b = this.getBoundingBox();
        double[] d = {Math.abs(p.x - b.maxX), Math.abs(p.x - b.minX), Math.abs(p.z - b.maxZ), Math.abs(p.z - b.minZ)};
        int best = 0;
        for (int i = 1; i < 4; i++) {
            if (d[i] < d[best]) {
                best = i;
            }
        }
        return best;
    }

    /** the X jumps to another place (away from the last hit) */
    private void rollMark(int face, Vec3 avoid) {
        float oldY = this.markY();
        int seed = this.random.nextInt();
        float y = this.randomMark(oldY);
        for (int i = 0; i < 8; i++) {
            if (this.markPosFor(face, seed, y).distanceTo(avoid) >= 0.7D) {
                break;
            }
            seed = this.random.nextInt();
            y = this.randomMark(oldY);
        }
        this.entityData.set(MARK_SEED, seed);
        this.entityData.set(MARK_Y, y);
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

    private void fixBox() {
        if (!this.ready) {
            return;
        }
        TreeTypes.Type t = this.type();
        if (t == null) {
            return;
        }
        AABB w = t.trunkBox(this.rot()).move(this.getX(), this.getY(), this.getZ());
        if (!w.equals(this.getBoundingBox())) {
            this.setBoundingBox(w);
        }
    }

    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);
        this.fixBox();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        this.fixBox();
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
        this.fixBox();
        if (this.level().isClientSide) {
            return;
        }
        long now = this.level().getGameTime();
        if ((now + this.getId()) % 40L == 0L) {
            boolean want = this.slot() < TreeSystem.density;
            if (want != this.isTreeActive()) {
                this.entityData.set(ACTIVE, want);
            }
        }
        long fs = this.fallStart();
        if (fs >= 0L) {
            long age = now - fs;
            if (age == FALL_TICKS - FALL_SOUND_LEAD) {
                this.playFallSound();
            }
            if (!this.landed && age >= FALL_TICKS) {
                this.land();
            }
            if (age >= FALL_TICKS + LIE_TICKS) {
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
        if (now - this.lastHit < HIT_GAP) {
            return true;
        }
        this.lastHit = now;
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(8.0D));
        Vec3 hit = this.getBoundingBox().clip(eye, end).orElse(new Vec3(this.getX(), this.getY() + this.markY(),
                this.getZ()));
        TreeTypes.Type t = this.type();
        // the X appears after the first hit; a hit close to it gives double wood
        int face = this.faceOf(hit);
        Vec3 mp = this.markPos(face);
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
        // after every hit the X jumps to a new place
        this.rollMark(face, hit);
        this.entityData.set(HIT_TIME, now);
        if (fell) {
            this.fell(p);
        }
        return true;
    }

    private void fell(ServerPlayer p) {
        long now = this.level().getGameTime();
        double dx = this.getX() - p.getX();
        double dz = this.getZ() - p.getZ();
        this.entityData.set(FALL_YAW, (float) Math.toDegrees(Math.atan2(dz, dx)));
        this.entityData.set(FALL_START, now);
        TreeSystem.addPending(this);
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
        return this.standing() && this.isTreeActive();
    }

    @Override
    public boolean isPickable() {
        return this.standing() && this.isTreeActive();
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
        this.entityData.set(MARK_SEED, t.getInt("MarkSeed"));
        this.entityData.set(HIT_TIME, t.contains("HitTime") ? t.getLong("HitTime") : -1L);
        this.landed = t.getBoolean("Landed");
        this.entityData.set(ACTIVE, this.slot() < TreeSystem.density);
        this.fixBox();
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
        t.putInt("MarkSeed", this.markSeed());
        t.putLong("HitTime", this.hitTime());
        t.putBoolean("Landed", this.landed);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
