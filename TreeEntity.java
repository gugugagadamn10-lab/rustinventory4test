package com.rustinv;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
    private static final EntityDataAccessor<Boolean> ACTIVE = SynchedEntityData.defineId(TreeEntity.class,
            EntityDataSerializers.BOOLEAN);

    /** ticks the tree needs to fall, and ticks it then lies on the ground */
    public static final int FALL_TICKS = 40;
    public static final int LIE_TICKS = 200;
    private static final int HIT_GAP = 6;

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
        float mark = this.markY();
        boolean bonus = Math.abs(hit.y - (this.getY() + mark)) <= 0.5D;
        float hp = this.entityData.get(HP) - tool.damage();
        boolean fell = hp <= 0.0F;
        int wood = Math.round(tool.yield() * (bonus ? 2.0F : 1.0F)) + (fell ? tool.yield() : 0);
        this.entityData.set(HP, Math.max(0.0F, hp));
        CraftRecipes.give(p, Items.COAL, wood);

        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()), hit.x,
                hit.y, hit.z, 10, 0.12D, 0.12D, 0.12D, 0.05D);
        TreeTypes.Type t = this.type();
        double top = t == null ? 5.0D : Math.min(t.h, t.trunkH + 4.0D);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()),
                this.getX(), this.getY() + top, this.getZ(), 8, 1.2D, 0.6D, 1.2D, 0.02D);
        sl.playSound(null, hit.x, hit.y, hit.z, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.8F,
                0.8F + this.random.nextFloat() * 0.3F);
        if (bonus) {
            sl.playSound(null, hit.x, hit.y, hit.z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F,
                    1.6F);
        }
        this.entityData.set(MARK_Y, this.randomMark(mark));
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
        this.level().playSound(null, this.getX(), this.getY() + 1.0D, this.getZ(), SoundEvents.WOOD_BREAK,
                SoundSource.BLOCKS, 2.0F, 0.6F);
        TreeSystem.addPending(this);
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
        sl.playSound(null, x, this.getY(), z, SoundEvents.WOOD_FALL, SoundSource.BLOCKS, 2.5F, 0.5F);
        sl.playSound(null, x, this.getY(), z, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 2.0F, 0.6F);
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
        t.putBoolean("Landed", this.landed);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
