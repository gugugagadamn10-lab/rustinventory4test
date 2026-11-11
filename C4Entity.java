package com.rustinv;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.fuse = t.contains("Fuse") ? t.getInt("Fuse") : FUSE;
        this.group = t.getLong("Group");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Fuse", this.fuse);
        t.putLong("Group", this.group);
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
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS,
                2.0F, 0.8F);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(), 3, 0.3D, 0.3D, 0.3D,
                    0.0D);
        }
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
            BuildRaid.c4(level, target);
        }
        this.discard();
    }
}
