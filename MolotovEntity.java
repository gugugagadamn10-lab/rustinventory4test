package com.rustinv;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The thrown bottle. It flies like a normal throwable, but never farther than MolotovSystem.MAX_RANGE blocks: when that
 * distance is reached it loses all its horizontal speed and drops. It shatters on the first thing it touches.
 */
public class MolotovEntity extends ThrowableItemProjectile {
    private double ox;
    private double oz;
    private boolean originSet;

    public MolotovEntity(EntityType<? extends MolotovEntity> type, Level level) {
        super(type, level);
    }

    public MolotovEntity(Level level, LivingEntity shooter) {
        super(MolotovSystem.THROWN.get(), shooter, level);
    }

    @Override
    protected Item getDefaultItem() {
        return MolotovSystem.MOLOTOV.get();
    }

    @Override
    protected float getGravity() {
        return MolotovSystem.GRAVITY;
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            if (this.tickCount > 200 || this.isInWater()) {
                this.shatter(this.position());
                return;
            }
            if (!this.originSet) {
                this.ox = this.getX();
                this.oz = this.getZ();
                this.originSet = true;
            }
            // never let the bottle get farther than MAX_RANGE from the place it was thrown from
            double dx = this.getX() - this.ox;
            double dz = this.getZ() - this.oz;
            double rest = MolotovSystem.MAX_RANGE - Math.sqrt(dx * dx + dz * dz);
            Vec3 m = this.getDeltaMovement();
            if (rest <= 0.0D) {
                this.setDeltaMovement(0.0D, Math.min(m.y, 0.0D), 0.0D);
            } else {
                double h = Math.sqrt(m.x * m.x + m.z * m.z);
                if (h > rest) {
                    double k = rest / h;
                    this.setDeltaMovement(m.x * k, m.y, m.z * k);
                }
            }
        }
        super.tick();
    }

    @Override
    protected void onHit(HitResult hit) {
        if (!this.level().isClientSide) {
            this.shatter(hit.getLocation());
        }
    }

    private void shatter(Vec3 hit) {
        if (this.isRemoved()) {
            return;
        }
        Level level = this.level();
        Vec3 ground = this.groundBelow(hit);
        level.playSound(null, ground.x, ground.y, ground.z, MolotovSystem.EXPLOSION.get(), SoundSource.NEUTRAL, 2.0F,
                1.0F);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLAME, ground.x, ground.y + 0.3D, ground.z, 40, 0.5D, 0.3D, 0.5D, 0.05D);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, ground.x, ground.y + 0.3D, ground.z, 10, 0.4D, 0.3D, 0.4D,
                    0.02D);
        }
        boolean wet = !level.getFluidState(BlockPos.containing(ground.x, ground.y + 0.1D, ground.z)).isEmpty();
        if (!wet) {
            MolotovFireEntity fire = MolotovSystem.FIRE.get().create(level);
            if (fire != null) {
                fire.moveTo(ground.x, ground.y, ground.z, 0.0F, 0.0F);
                level.addFreshEntity(fire);
            }
        }
        this.discard();
    }

    /**
     * The fire lies on the ground: from the point of impact (moved a little back, away from the wall that was hit)
     * a ray goes down through the blocks and through the solid building pieces; the nearest surface is where it lands.
     */
    private Vec3 groundBelow(Vec3 hit) {
        Level level = this.level();
        Vec3 m = this.getDeltaMovement();
        Vec3 back = m.lengthSqr() > 1.0E-6D ? m.normalize().scale(-0.4D) : Vec3.ZERO;
        Vec3 from = hit.add(back);
        Vec3 to = from.add(0.0D, -6.0D, 0.0D);
        Vec3 best = null;
        double bestDist = Double.MAX_VALUE;
        BlockHitResult br = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                this));
        if (br.getType() == HitResult.Type.BLOCK) {
            best = br.getLocation();
            bestDist = from.distanceToSqr(best);
        }
        for (BuildPieceEntity b : level.getEntitiesOfClass(BuildPieceEntity.class, new AABB(from, to).inflate(0.1D))) {
            if (!b.canBeCollidedWith()) {
                continue;
            }
            Optional<Vec3> h = b.getBoundingBox().clip(from, to);
            if (h.isPresent()) {
                double d = from.distanceToSqr(h.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = h.get();
                }
            }
        }
        return best != null ? best : hit;
    }
}
