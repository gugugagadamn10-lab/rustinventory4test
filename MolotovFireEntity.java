package com.rustinv;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/**
 * The fire a molotov leaves. It burns MolotovSystem.FIRE_TICKS (20 s) and has an invisible, non-solid hit box.
 *  - every STRUCTURE_INTERVAL ticks it damages the wooden building pieces whose box touches its own hit box,
 *    by an equal fixed portion (see MolotovSystem.molotovsNeeded), each piece (group of boxes) once;
 *  - every PLAYER_INTERVAL ticks it takes 1 heart from every player standing inside it.
 * Nothing else is hurt.
 */
public class MolotovFireEntity extends Entity {
    private int age;

    public MolotovFireEntity(EntityType<? extends MolotovFireEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.age = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", this.age);
    }

    @Override
    public void tick() {
        super.tick();
        Level level = this.level();
        if (level.isClientSide) {
            if (this.tickCount % 3 == 0) {
                level.addParticle(ParticleTypes.SMOKE, this.getX() + (this.random.nextDouble() - 0.5D) * 1.2D,
                        this.getY() + 1.0D + this.random.nextDouble() * 0.8D,
                        this.getZ() + (this.random.nextDouble() - 0.5D) * 1.2D, 0.0D, 0.03D, 0.0D);
            }
            return;
        }
        if (this.age >= MolotovSystem.FIRE_TICKS) {
            this.discard();
            return;
        }
        if (this.age % MolotovSystem.STRUCTURE_INTERVAL == 0) {
            this.burnStructures(level);
        }
        if (this.age % MolotovSystem.PLAYER_INTERVAL == 0) {
            this.burnPlayers(level);
        }
        if (this.age % 40 == 0) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FIRE_AMBIENT,
                    SoundSource.BLOCKS, 0.7F, 0.9F + this.random.nextFloat() * 0.2F);
        }
        this.age++;
    }

    private void burnStructures(Level level) {
        Set<Long> seen = new HashSet<>();
        for (BuildPieceEntity p : level.getEntitiesOfClass(BuildPieceEntity.class, this.getBoundingBox())) {
            if (p.isRemoved() || !seen.add(p.group())) {
                continue;
            }
            int need = MolotovSystem.molotovsNeeded(p);
            if (need <= 0) {
                continue;
            }
            // one molotov in total = max HP / need; every portion is 1/40 of it (a power-of-two fraction for these HP values: no rounding)
            float portion = p.maxHp() / need / MolotovSystem.STRUCTURE_HITS;
            BuildRaid.damage(level, p, portion, "Коктейль Молотова", true, false);
        }
    }

    private void burnPlayers(Level level) {
        DamageSource fire = level.damageSources().onFire();
        for (Player pl : level.getEntitiesOfClass(Player.class, this.getBoundingBox())) {
            if (pl.isAlive() && !pl.isSpectator() && !pl.isCreative()) {
                pl.hurt(fire, MolotovSystem.PLAYER_DAMAGE);
            }
        }
    }

    // a transparent hit box: nothing can hit it, push it or collide with it
    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return true;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
