package com.rustinv;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A C4 charge stuck on a building piece (placed with left click while holding jeg:explosive_charge and aiming at a
 * piece). Beeps, then after FUSE ticks deals C4 damage to the piece it is stuck to.
 */
public class C4Entity extends Entity {
    public static final int FUSE = 200;
    /** bean grenades may fizzle out */
    public static final float DUD_CHANCE = 0.15F;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(C4Entity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FACE = SynchedEntityData.defineId(C4Entity.class,
            EntityDataSerializers.INT);
    private int fuse = FUSE;
    private long group;

    public C4Entity(EntityType<? extends C4Entity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void attach(long group) {
        this.group = group;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(KIND, 0);
        this.entityData.define(FACE, Direction.NORTH.get3DDataValue());
    }

    /** the side of the wall the charge is stuck on (the direction it looks to) */
    public Direction face() {
        return Direction.from3DDataValue(this.entityData.get(FACE));
    }

    public void setFace(Direction d) {
        this.entityData.set(FACE, d.get3DDataValue());
    }

    /** 0 = C4, 1 = bean grenade, 2 = satchel of bean grenades */
    public int kind() {
        return this.entityData.get(KIND);
    }

    public void setKind(int k) {
        this.entityData.set(KIND, k);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.fuse = t.contains("Fuse") ? t.getInt("Fuse") : FUSE;
        this.group = t.getLong("Group");
        this.setKind(t.getInt("Kind"));
        this.entityData.set(FACE, t.contains("Face") ? t.getInt("Face") : Direction.NORTH.get3DDataValue());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Fuse", this.fuse);
        t.putLong("Group", this.group);
        t.putInt("Kind", this.kind());
        t.putInt("Face", this.entityData.get(FACE));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        this.fuse--;
        int left = this.fuse;
        if (this.kind() == 2) {
            // the satchel: its own charging sound (about 5 s long), twice during the fuse
            if (left == FUSE - 1 || left == FUSE - 100) {
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(), TreeSystem.SATCHEL_TICK.get(),
                        SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            if (left <= 0) {
                this.explode();
            }
            return;
        }
        boolean beep = left > 60 ? left % 20 == 0 : (left > 20 ? left % 10 == 0 : left % 4 == 0);
        if (beep && left > 0) {
            SoundEvent s = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jeg", "item.beep"));
            if (s == null) {
                s = SoundEvents.COMPARATOR_CLICK;
            }
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), s, SoundSource.BLOCKS, 1.0F,
                    left > 60 ? 1.0F : 1.4F);
        }
        if (left <= 0) {
            this.explode();
        }
    }

    private void explode() {
        Level level = this.level();
        int kind = this.kind();
        if (kind > 0 && level.random.nextFloat() < DUD_CHANCE) {
            // fizzled out: falls down as an item and has to be picked up again
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 1.0F, 1.2F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY(), this.getZ(), 8, 0.1D, 0.1D, 0.1D,
                        0.01D);
            }
            ItemStack back = new ItemStack(kind == 1 ? BuildSystem.BEAN_GRENADE.get() : BuildSystem.BEAN_SATCHEL.get());
            ItemEntity it = new ItemEntity(level, this.getX(), this.getY(), this.getZ(), back);
            it.setPickUpDelay(10);
            level.addFreshEntity(it);
            this.discard();
            return;
        }
        if (kind == 2) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), TreeSystem.SATCHEL_BOOM.get(),
                    SoundSource.BLOCKS, 4.0F, 1.0F);
        } else {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE,
                    SoundSource.BLOCKS, 2.0F, 0.8F);
        }
        ExplosionFx.boom(level, this.getX(), this.getY(), this.getZ(), kind == 1 ? 0.55F : (kind == 2 ? 0.75F : 1.0F));
        BuildPieceEntity target = null;
        for (BuildPieceEntity o : level.getEntitiesOfClass(BuildPieceEntity.class,
                new AABB(this.position(), this.position()).inflate(0.6D))) {
            if (o.group() == this.group) {
                target = o;
                break;
            }
        }
        if (target == null) {
            target = BuildRaid.nearest(level, this.position(), 0.5D);
        }
        if (target != null) {
            BuildRaid.charge(level, target, kind);
        }
        this.discard();
    }
}
