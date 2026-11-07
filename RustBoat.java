package com.rustinv;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Motor boat: floats, solid hitbox, 3 seats, motor menu with 1 fuel slot (magma cream). */
public class RustBoat extends Entity implements GeoEntity {
    /** Model scale (model is ~2.9 blocks long at 1.0). */
    public static final float SCALE = 2.0F;
    public static final float W = 3.0F, H = 0.8F;
    /** Seats in model pixels: {x, z, top y}. Model front (bow) is +z, motor at -z. */
    private static final double[][] SEATS = {{0, -19.5, 7}, {0, -4.5, 7}, {0, 10, 8}};
    /** Motor box in model pixels: min xyz, max xyz. */
    private static final double[] MOTOR = {-4.5, 0, -29.5, 3.5, 13, -19.5};
    private static final double DRAFT = 0.08;
    /** 30 magma cream per minute. */
    private static final int TICKS_PER_FUEL = 40;

    private static final EntityDataAccessor<Boolean> ENGINE = SynchedEntityData.defineId(RustBoat.class, EntityDataSerializers.BOOLEAN);

    public final SimpleContainer fuel = new SimpleContainer(1);
    private int fuelTicks;
    private int lerpSteps;
    private float yawVel;
    private double lerpX, lerpY, lerpZ, lerpYRot, lerpXRot;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public RustBoat(EntityType<? extends RustBoat> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(ENGINE, false);
    }

    public boolean isEngineOn() {
        return this.entityData.get(ENGINE);
    }

    private void setEngine(boolean on) {
        this.entityData.set(ENGINE, on);
    }

    /** Called from the menu button (server side). */
    public void toggleEngine() {
        if (isEngineOn()) {
            setEngine(false);
        } else if (fuelTicks > 0 || fuel.getItem(0).is(Items.MAGMA_CREAM)) {
            setEngine(true);
        }
    }

    // ---------- interaction ----------

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // with the "pickupkey" mod interaction goes through its key (E)
        if (ModList.get().isLoaded("pickupkey") || player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        use(player);
        return InteractionResult.CONSUME;
    }

    /** Server side: sit on a free seat or open the motor menu depending on where the player looks. */
    public void use(Player player) {
        if (level().isClientSide) return;
        if (hitsMotor(player)) {
            if (player instanceof ServerPlayer sp) {
                NetworkHooks.openScreen(sp, new SimpleMenuProvider(
                        (id, inv, p) -> new BoatMenu(id, inv, this),
                        Component.translatable("gui.rustinventory.boat.title")),
                        buf -> buf.writeVarInt(getId()));
            }
            return;
        }
        if (getPassengers().size() < 3 && !hasPassenger(player)) {
            player.startRiding(this);
        }
    }

    @Override
    public boolean canRiderInteract() {
        return true;
    }

    /** Ray from the player's eyes against the motor box (in boat-local space). */
    public boolean hitsMotor(Player p) {
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rx = -fz, rz = fx;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        double s = SCALE / 16.0;
        Vec3 rel = eye.subtract(position());
        double[] o = {rel.x * rx + rel.z * rz, rel.y, rel.x * fx + rel.z * fz};
        double[] d = {look.x * rx + look.z * rz, look.y, look.x * fx + look.z * fz};
        double tmin = 0, tmax = 5.5;
        for (int i = 0; i < 3; i++) {
            double lo = MOTOR[i] * s - 0.12, hi = MOTOR[i + 3] * s + 0.12;
            if (Math.abs(d[i]) < 1e-9) {
                if (o[i] < lo || o[i] > hi) return false;
            } else {
                double t1 = (lo - o[i]) / d[i], t2 = (hi - o[i]) / d[i];
                if (t1 > t2) { double t = t1; t1 = t2; t2 = t; }
                tmin = Math.max(tmin, t1);
                tmax = Math.min(tmax, t2);
                if (tmin > tmax) return false;
            }
        }
        return true;
    }

    // ---------- riding ----------

    @Override
    protected boolean canAddPassenger(Entity p) {
        return getPassengers().size() < 3;
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        Entity e = getFirstPassenger();
        return e instanceof LivingEntity le ? le : null;
    }

    @Override
    protected void positionRider(Entity p, MoveFunction cb) {
        if (!hasPassenger(p)) return;
        int i = Math.min(getPassengers().indexOf(p), 2);
        double s = SCALE / 16.0;
        double lz = SEATS[i][1] * s, top = SEATS[i][2] * s;
        double yaw = Math.toRadians(getYRot());
        cb.accept(p, getX() - Math.sin(yaw) * lz, getY() + top - 0.1 + p.getMyRidingOffset(), getZ() + Math.cos(yaw) * lz);
    }

    @Override
    public boolean isControlledByLocalInstance() {
        Entity c = getControllingPassenger();
        if (c instanceof Player pl) return pl.isLocalPlayer();
        return !level().isClientSide;
    }

    // ---------- solid / misc ----------

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public float getPickRadius() {
        return 0.8F;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.0);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        if (src.getEntity() instanceof Player p && p.getAbilities().instabuild) {
            discard();
            return true;
        }
        return false;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) {
            Containers.dropContents(level(), blockPosition(), fuel);
            fuel.clearContent();
        }
        super.remove(reason);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yr, float xr, int steps, boolean teleport) {
        lerpX = x; lerpY = y; lerpZ = z; lerpYRot = yr; lerpXRot = xr;
        lerpSteps = 10;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setEngine(tag.getBoolean("Engine"));
        fuelTicks = tag.getInt("FuelTicks");
        if (tag.contains("Fuel")) fuel.setItem(0, ItemStack.of(tag.getCompound("Fuel")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Engine", isEngineOn());
        tag.putInt("FuelTicks", fuelTicks);
        tag.put("Fuel", fuel.getItem(0).save(new CompoundTag()));
    }

    // ---------- tick ----------

    @Override
    public void tick() {
        super.tick();
        // client interpolation for boats we don't control
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
        } else if (lerpSteps > 0) {
            double nx = getX() + (lerpX - getX()) / lerpSteps;
            double ny = getY() + (lerpY - getY()) / lerpSteps;
            double nz = getZ() + (lerpZ - getZ()) / lerpSteps;
            setYRot(getYRot() + (float) Mth.wrapDegrees(lerpYRot - getYRot()) / lerpSteps);
            setXRot(getXRot() + (float) (lerpXRot - getXRot()) / lerpSteps);
            lerpSteps--;
            setPos(nx, ny, nz);
            setRot(getYRot(), getXRot());
        }

        if (!level().isClientSide) fuelTick();

        if (isControlledByLocalInstance()) {
            float fwd = 0, turn = 0;
            LivingEntity d = getControllingPassenger();
            if (d != null && isEngineOn()) {
                fwd = d.zza;
                turn = d.xxa;
            }
            float oldYaw = getYRot();
            Vec3 oldPos = position();
            physics(fwd, turn);
            float dyaw = getYRot() - oldYaw;
            carryStanding(position().subtract(oldPos), dyaw);
        } else {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    private void fuelTick() {
        if (!isEngineOn()) return;
        if (fuelTicks > 0) {
            fuelTicks--;
            return;
        }
        ItemStack st = fuel.getItem(0);
        if (st.is(Items.MAGMA_CREAM)) {
            st.shrink(1);
            if (st.isEmpty()) fuel.setItem(0, ItemStack.EMPTY);
            fuel.setChanged();
            fuelTicks = TICKS_PER_FUEL;
        } else {
            setEngine(false);
        }
    }

    private double waterSurface() {
        for (int dy = 1; dy >= -2; dy--) {
            BlockPos pos = BlockPos.containing(getX(), getY() + dy, getZ());
            FluidState fs = level().getFluidState(pos);
            if (fs.is(FluidTags.WATER)) return pos.getY() + fs.getHeight(level(), pos);
        }
        return Double.NaN;
    }

    private void physics(float fwd, float turn) {
        Vec3 v = getDeltaMovement();
        double surface = waterSurface();
        boolean water = !Double.isNaN(surface);
        double vy;
        double vx = v.x, vz = v.z;
        if (water) {
            vy = Mth.clamp((surface - DRAFT - getY()) * 0.35, -0.2, 0.2);
            double yawR = Math.toRadians(getYRot());
            double fx = -Math.sin(yawR), fz = Math.cos(yawR);
            double speed = Math.sqrt(vx * vx + vz * vz);
            float want = -Math.signum(turn) * (1.5F + 2.5F * (float) Math.min(speed / 0.25, 1.0));
            yawVel += (want - yawVel) * 0.15F;
            if (Math.abs(yawVel) < 0.02F) yawVel = 0;
            setYRot(getYRot() + yawVel);
            yawR = Math.toRadians(getYRot());
            fx = -Math.sin(yawR);
            fz = Math.cos(yawR);
            if (fwd > 0) { vx += fx * 0.016; vz += fz * 0.016; }
            else if (fwd < 0) { vx -= fx * 0.007; vz -= fz * 0.007; }
            double along = vx * fx + vz * fz;
            double lx = vx - along * fx, lz = vz - along * fz;
            vx = fx * along * 0.975 + lx * 0.8;
            vz = fz * along * 0.975 + lz * 0.8;
        } else {
            vy = v.y - 0.04;
            if (onGround()) { vx *= 0.6; vz *= 0.6; } else { vx *= 0.98; vz *= 0.98; }
        }
        setDeltaMovement(vx, vy, vz);
        move(MoverType.SELF, getDeltaMovement());
    }

    /** Players / mobs standing on the deck are carried along. */
    private void carryStanding(Vec3 d, float dyaw) {
        if (d.lengthSqr() < 1e-8 && Math.abs(dyaw) < 1e-4) return;
        AABB box = getBoundingBox();
        List<Entity> list = level().getEntities(this, box.inflate(0.1, 0.3, 0.1).move(0, 0.1, 0),
                e -> e.isAlive() && !e.isPassenger() && !e.noPhysics && e.onGround()
                        && e.getY() >= box.maxY - 0.2
                        && (level().isClientSide ? (e instanceof Player p && p.isLocalPlayer()) : !(e instanceof Player)));
        double r = Math.toRadians(dyaw), c = Math.cos(r), s = Math.sin(r);
        for (Entity e : list) {
            double rx = e.getX() - getX(), rz = e.getZ() - getZ();
            double nx = rx * c - rz * s, nz = rx * s + rz * c;
            e.move(MoverType.SELF, new Vec3(d.x + (nx - rx), 0, d.z + (nz - rz)));
        }
    }

    // ---------- GeckoLib ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
