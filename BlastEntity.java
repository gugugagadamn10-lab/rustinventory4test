package com.rustinv;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * The small explosion left by an explosive round. It is a real entity: it exists for LIFE ticks (so scripts and other
 * mods can see it) and deals its damage once, on its first tick. No block damage, no knockback (see NoKnockback).
 */
public class BlastEntity extends Entity {
    public static final int LIFE = 14;
    public static final double RADIUS = 2.5D;
    public static final float DAMAGE = 12.0F;

    private UUID owner;

    public BlastEntity(EntityType<? extends BlastEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void setOwner(Entity e) {
        this.owner = e == null ? null : e.getUUID();
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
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
        if (this.tickCount == 1) {
            explode();
        }
        if (this.tickCount >= LIFE) {
            this.discard();
        }
    }

    private void explode() {
        Level level = this.level();
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS,
                0.7F, 1.5F);
        Entity ownerEntity = null;
        if (this.owner != null && level instanceof net.minecraft.server.level.ServerLevel sl) {
            ownerEntity = sl.getEntity(this.owner);
        }
        DamageSource src = level.damageSources().explosion(this, ownerEntity);
        Vec3 c = this.position();
        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(RADIUS));
        for (LivingEntity le : list) {
            if (le.getUUID().equals(this.owner)) {
                continue;
            }
            double d = le.position().add(0.0D, le.getBbHeight() / 2.0D, 0.0D).distanceTo(c);
            if (d > RADIUS) {
                continue;
            }
            float amount = DAMAGE * (float) (0.3D + 0.7D * (1.0D - d / RADIUS));
            le.hurt(src, amount);
        }
    }
}
