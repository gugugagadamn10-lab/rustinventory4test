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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/**
 * A barrel on a junk pile. 50 hit points; it is broken only by the player's tools (JunkSystem.onAttack), nothing else
 * hurts it. It is solid, so one cannot walk through it. When it breaks, its loot falls out and the pile is told.
 */
public class JunkBarrelEntity extends Entity {
    public static final int MAX_HP = 50;

    private static final EntityDataAccessor<Integer> HP = SynchedEntityData.defineId(JunkBarrelEntity.class,
            EntityDataSerializers.INT);
    /** 0 = white, 1 = blue */
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(JunkBarrelEntity.class,
            EntityDataSerializers.INT);
    /** quarter turns of the model */
    private static final EntityDataAccessor<Integer> TURN = SynchedEntityData.defineId(JunkBarrelEntity.class,
            EntityDataSerializers.INT);

    private int pile;
    private boolean broken;

    public JunkBarrelEntity(EntityType<? extends JunkBarrelEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public void setup(int variant, int turn, int pileId) {
        this.entityData.set(VARIANT, variant);
        this.entityData.set(TURN, turn & 3);
        this.pile = pileId;
    }

    public int hp() {
        return this.entityData.get(HP);
    }

    public int variant() {
        return this.entityData.get(VARIANT);
    }

    public int turn() {
        return this.entityData.get(TURN);
    }

    public int pileId() {
        return this.pile;
    }

    /** a hit by a tool: damage hit points off (server only) */
    public void hit(Player by, int damage) {
        Level level = this.level();
        if (level.isClientSide || this.broken) {
            return;
        }
        int hp = this.hp() - damage;
        BlockParticleOption chips = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BARREL.defaultBlockState());
        if (hp > 0) {
            this.entityData.set(HP, hp);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOOD_HIT, SoundSource.BLOCKS,
                    1.0F, 0.8F + this.random.nextFloat() * 0.4F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(chips, this.getX(), this.getY() + 0.5D, this.getZ(), 8, 0.3D, 0.3D, 0.3D, 0.05D);
            }
            return;
        }
        this.broken = true;
        this.entityData.set(HP, 0);
        level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.2F,
                0.9F + this.random.nextFloat() * 0.2F);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(chips, this.getX(), this.getY() + 0.5D, this.getZ(), 30, 0.4D, 0.4D, 0.4D, 0.1D);
            JunkSystem.dropLoot(sl, this.getX(), this.getY() + 0.4D, this.getZ());
            JunkSystem.barrelBroken(sl.getServer(), this.pile);
        }
        this.discard();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(HP, MAX_HP);
        this.entityData.define(VARIANT, 0);
        this.entityData.define(TURN, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.entityData.set(HP, t.contains("Hp") ? t.getInt("Hp") : MAX_HP);
        this.entityData.set(VARIANT, t.getInt("Variant"));
        this.entityData.set(TURN, t.getInt("Turn") & 3);
        this.pile = t.getInt("Pile");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Hp", this.hp());
        t.putInt("Variant", this.variant());
        t.putInt("Turn", this.turn());
        t.putInt("Pile", this.pile);
    }

    /** nothing but the tools can hurt it */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return true;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
