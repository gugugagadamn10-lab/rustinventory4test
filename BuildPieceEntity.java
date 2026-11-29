package com.rustinv;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;

/**
 * One box of a building piece. It is an entity, not a block, so it never replaces or breaks the blocks it stands on
 * or in (grass stays untouched). It has a solid collision box (like a boat) and does not move.
 * A piece with several boxes (doorway, stairs) is a group: the box with master == true carries the piece data.
 */
public class BuildPieceEntity extends Entity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ROT = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MASTER = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.BOOLEAN);
    /** own box relative to the entity position: min x, min y, min z, max x, max y, max z */
    private static final EntityDataAccessor<Float> X0 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> Y0 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> Z0 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> X1 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> Y1 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> Z1 = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    /** bottom centre of the whole piece (needed to snap other pieces to it) */
    private static final EntityDataAccessor<Float> AX = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AY = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AZ = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);

    /** -1 straw, 0 wood, 1 stone, 2 metal */
    private static final EntityDataAccessor<Integer> TIER = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HP = SynchedEntityData.defineId(BuildPieceEntity.class, EntityDataSerializers.FLOAT);

    /** doors: swung open / has a code lock (the code itself and the authorised players stay on the server) */
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> WINDOW = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.BOOLEAN);

    /** furnace: switched on (burning) */
    private static final EntityDataAccessor<Boolean> FURN_ON = SynchedEntityData.defineId(BuildPieceEntity.class,
            EntityDataSerializers.BOOLEAN);

    /** furnace: fuel, charcoal, 3 ore slots, 3 result slots (server side; the client only needs the menu) */
    private final net.minecraft.world.SimpleContainer furnace = FurnaceLogic.newContainer();
    /** furnace: smelting progress of every ore slot (ticks) and the burning fuel left (in slot-ticks) */
    private final int[] furnaceProgress = new int[FurnaceLogic.LANES];
    private int furnaceBurn;

    /** large box: the contents (server side; the client only needs the menu) */
    private final net.minecraft.world.SimpleContainer chest = new net.minecraft.world.SimpleContainer(54);

    private String code = "";
    private final java.util.Set<UUID> authorised = new java.util.HashSet<>();

    private long lastHit;
    private UUID owner;
    private long group;
    /** false while the super constructor runs (entity data is not defined yet at that point) */
    private boolean ready;

    public BuildPieceEntity(EntityType<? extends BuildPieceEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.ready = true;
    }

    /** server side: configure this box. box is in world space. */
    public void setup(BuildPiece kind, int rot, boolean master, AABB box, double ax, double ay, double az, long group,
            UUID owner) {
        this.entityData.set(KIND, kind.ordinal());
        this.entityData.set(ROT, rot);
        this.entityData.set(MASTER, master);
        this.entityData.set(AX, (float) ax);
        this.entityData.set(AY, (float) ay);
        this.entityData.set(AZ, (float) az);
        double px = (box.minX + box.maxX) / 2.0D;
        double pz = (box.minZ + box.maxZ) / 2.0D;
        this.entityData.set(X0, (float) (box.minX - px));
        this.entityData.set(Y0, 0.0F);
        this.entityData.set(Z0, (float) (box.minZ - pz));
        this.entityData.set(X1, (float) (box.maxX - px));
        this.entityData.set(Y1, (float) (box.maxY - box.minY));
        this.entityData.set(Z1, (float) (box.maxZ - pz));
        this.group = group;
        this.owner = owner;
        this.setPos(px, box.minY, pz);
        this.fixBox();
    }

    public BuildPiece kind() {
        return BuildPiece.byOrdinal(this.entityData.get(KIND));
    }

    public int rot() {
        return this.entityData.get(ROT);
    }

    public boolean isMaster() {
        return this.entityData.get(MASTER);
    }

    public double anchorX() {
        return this.entityData.get(AX);
    }

    public double anchorY() {
        return this.entityData.get(AY);
    }

    public double anchorZ() {
        return this.entityData.get(AZ);
    }

    /** tier -1 is straw (10 hit points, any tool breaks it), 0 wood, 1 stone, 2 metal */
    public static float maxHp(int tier) {
        return tier < 0 ? 10.0F : (tier == 0 ? 250.0F : (tier == 1 ? 500.0F : 1000.0F));
    }

    public int tier() {
        return this.entityData.get(TIER);
    }

    public float hp() {
        return this.entityData.get(HP);
    }

    /** the doors (metal and wooden), the box and the furnace always have 250 hit points */
    public static float maxHp(BuildPiece kind, int tier) {
        return kind == BuildPiece.LADDER ? 100.0F : kind == BuildPiece.DOOR || kind == BuildPiece.WOODEN_DOOR || kind == BuildPiece.CHEST
                || kind == BuildPiece.FURNACE ? 250.0F
                : (kind == BuildPiece.MVK_DOOR ? 750.0F : maxHp(tier));
    }

    public float maxHp() {
        return maxHp(this.kind(), this.tier());
    }

    // ---------------------------------------------------------------------------------------- door state

    public boolean isOpen() {
        return this.entityData.get(OPEN);
    }

    /** MVK door: the shell (window) is open, shots can fly through it */
    public boolean isWindowOpen() {
        return this.entityData.get(WINDOW);
    }

    public void setWindowOpen(boolean o) {
        this.entityData.set(WINDOW, o);
    }

    /** is this world point inside the opened window of the MVK door? */
    public boolean windowHit(net.minecraft.world.phys.Vec3 p) {
        if (this.kind() != BuildPiece.MVK_DOOR || !this.isWindowOpen()) {
            return false;
        }
        double[] l = BuildPiece.rotate(p.x - this.anchorX(), p.z - this.anchorZ(), (4 - this.rot()) % 4);
        double y = p.y - this.anchorY();
        return Math.abs(l[0]) <= 0.28D && y >= 1.345D && y <= 1.59D;
    }

    /** the contents of the large box */
    public net.minecraft.world.SimpleContainer chest() {
        return this.chest;
    }

    public net.minecraft.world.SimpleContainer furnace() {
        return this.furnace;
    }

    public boolean furnaceOn() {
        return this.entityData.get(FURN_ON);
    }

    public void setFurnaceOn(boolean on) {
        if (this.entityData.get(FURN_ON) != on) {
            this.entityData.set(FURN_ON, on);
        }
    }

    public int[] furnaceProgress() {
        return this.furnaceProgress;
    }

    public int furnaceBurn() {
        return this.furnaceBurn;
    }

    public void setFurnaceBurn(int v) {
        this.furnaceBurn = v;
    }

    /** what a destroyed piece leaves in a loot bag (null: nothing) */
    private net.minecraft.world.SimpleContainer leftovers() {
        BuildPiece k = this.kind();
        return k == BuildPiece.CHEST ? this.chest : (k == BuildPiece.FURNACE ? this.furnace : null);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        // a sleeping bag that is destroyed / demolished disappears from the list of its owner
        if (this.ready && this.kind() == BuildPiece.SLEEPING_BAG && reason.shouldDestroy()
                && !this.level().isClientSide && this.level().getServer() != null) {
            BagRegistry.get(this.level().getServer()).remove(this.group());
        }
        // a destroyed / demolished box leaves a loot bag with what it holds (30 minutes) (unloading a chunk does not)
        net.minecraft.world.SimpleContainer left = this.ready ? this.leftovers() : null;
        if (left != null && reason.shouldDestroy() && !this.level().isClientSide && !left.isEmpty()) {
            LootBagEntity bag = BuildSystem.LOOT_BAG.get().create(this.level());
            if (bag != null) {
                bag.setPos(this.getX(), this.getY(), this.getZ());
                bag.fill(left);
                this.level().addFreshEntity(bag);
            } else {
                net.minecraft.world.Containers.dropContents(this.level(), this.blockPosition(), left);
            }
            left.clearContent();
        }
        super.remove(reason);
    }

    public boolean hasLock() {
        return this.entityData.get(LOCKED);
    }

    /** swing the door: the box goes from the doorway opening to a half-open panel along the hinge side */
    public void setOpen(boolean open) {
        this.entityData.set(OPEN, open);
        double[] b = open ? new double[] {-0.5625D, 0.0D, 0.0D, -0.4375D, 2.0D, 1.0D}
                : new double[] {-0.5D, 0.0D, -0.0625D, 0.5D, 2.0D, 0.0625D};
        double[] a = BuildPiece.rotate(b[0], b[2], this.rot());
        double[] c = BuildPiece.rotate(b[3], b[5], this.rot());
        this.entityData.set(X0, (float) Math.min(a[0], c[0]));
        this.entityData.set(Z0, (float) Math.min(a[1], c[1]));
        this.entityData.set(X1, (float) Math.max(a[0], c[0]));
        this.entityData.set(Z1, (float) Math.max(a[1], c[1]));
        this.entityData.set(Y0, 0.0F);
        this.entityData.set(Y1, 2.0F);
        this.fixBox();
    }

    public void installLock(String code, UUID by) {
        this.code = code;
        this.authorised.clear();
        this.authorised.add(by);
        this.entityData.set(LOCKED, true);
        this.setOpen(false);
    }

    public boolean codeMatches(String c) {
        return this.hasLock() && this.code.equals(c);
    }

    public boolean isAuthorised(UUID id) {
        return this.authorised.contains(id);
    }

    public void authorise(UUID id) {
        this.authorised.add(id);
    }

    public void setTierHp(int tier, float hp) {
        this.entityData.set(TIER, tier);
        this.entityData.set(HP, hp);
    }

    public long lastHit() {
        return this.lastHit;
    }

    public void setLastHit(long t) {
        this.lastHit = t;
    }

    public long group() {
        return this.group;
    }

    public UUID owner() {
        return this.owner;
    }

    private AABB wanted() {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        return new AABB(x + this.entityData.get(X0), y + this.entityData.get(Y0), z + this.entityData.get(Z0),
                x + this.entityData.get(X1), y + this.entityData.get(Y1), z + this.entityData.get(Z1));
    }

    private void fixBox() {
        if (!this.ready) {
            return;
        }
        if (this.entityData.get(X1) - this.entityData.get(X0) > 0.0F) {
            AABB w = this.wanted();
            if (!w.equals(this.getBoundingBox())) {
                this.setBoundingBox(w);
            }
        }
    }

    /** the box relative to the entity position (client renderer) */
    public AABB localBox() {
        return new AABB(this.entityData.get(X0), this.entityData.get(Y0), this.entityData.get(Z0),
                this.entityData.get(X1), this.entityData.get(Y1), this.entityData.get(Z1));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        this.fixBox();
    }

    @Override
    public void tick() {
        // no super.tick(): the piece never moves; only keep the (non-standard) box in place
        this.fixBox();
        if (!this.level().isClientSide && this.ready && this.kind() == BuildPiece.FURNACE) {
            FurnaceLogic.tick(this);
        }
    }

    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);
        this.fixBox();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(KIND, 0);
        this.entityData.define(ROT, 0);
        this.entityData.define(MASTER, false);
        this.entityData.define(X0, 0.0F);
        this.entityData.define(Y0, 0.0F);
        this.entityData.define(Z0, 0.0F);
        this.entityData.define(X1, 0.0F);
        this.entityData.define(Y1, 0.0F);
        this.entityData.define(Z1, 0.0F);
        this.entityData.define(AX, 0.0F);
        this.entityData.define(AY, 0.0F);
        this.entityData.define(AZ, 0.0F);
        this.entityData.define(TIER, 0);
        this.entityData.define(HP, 250.0F);
        this.entityData.define(OPEN, false);
        this.entityData.define(LOCKED, false);
        this.entityData.define(WINDOW, false);
        this.entityData.define(FURN_ON, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.entityData.set(KIND, t.getInt("Kind"));
        this.entityData.set(ROT, t.getInt("Rot"));
        this.entityData.set(MASTER, t.getBoolean("Master"));
        this.entityData.set(X0, t.getFloat("X0"));
        this.entityData.set(Y0, t.getFloat("Y0"));
        this.entityData.set(Z0, t.getFloat("Z0"));
        this.entityData.set(X1, t.getFloat("X1"));
        this.entityData.set(Y1, t.getFloat("Y1"));
        this.entityData.set(Z1, t.getFloat("Z1"));
        this.entityData.set(AX, t.getFloat("AX"));
        this.entityData.set(AY, t.getFloat("AY"));
        this.entityData.set(AZ, t.getFloat("AZ"));
        this.entityData.set(TIER, t.getInt("Tier"));
        this.entityData.set(HP, t.contains("Hp") ? t.getFloat("Hp") : maxHp(t.getInt("Tier")));
        this.entityData.set(OPEN, t.getBoolean("Open"));
        this.entityData.set(WINDOW, t.getBoolean("Window"));
        this.entityData.set(LOCKED, t.getBoolean("Locked"));
        this.code = t.getString("Code");
        this.authorised.clear();
        net.minecraft.nbt.ListTag al = t.getList("Auth", 11);
        for (int i = 0; i < al.size(); i++) {
            this.authorised.add(net.minecraft.nbt.NbtUtils.loadUUID(al.get(i)));
        }
        this.chest.clearContent();
        if (t.contains("Items", 9)) {
            this.chest.fromTag(t.getList("Items", 10));
        }
        this.furnace.clearContent();
        if (t.contains("FItems", 9)) {
            this.furnace.fromTag(t.getList("FItems", 10));
        }
        this.entityData.set(FURN_ON, t.getBoolean("FOn"));
        int[] fp = t.getIntArray("FProg");
        for (int i = 0; i < this.furnaceProgress.length; i++) {
            this.furnaceProgress[i] = i < fp.length ? fp[i] : 0;
        }
        this.furnaceBurn = t.getInt("FBurn");
        this.lastHit = t.getLong("LastHit");
        this.group = t.getLong("Group");
        this.owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
        this.fixBox();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Kind", this.entityData.get(KIND));
        t.putInt("Rot", this.entityData.get(ROT));
        t.putBoolean("Master", this.entityData.get(MASTER));
        t.putFloat("X0", this.entityData.get(X0));
        t.putFloat("Y0", this.entityData.get(Y0));
        t.putFloat("Z0", this.entityData.get(Z0));
        t.putFloat("X1", this.entityData.get(X1));
        t.putFloat("Y1", this.entityData.get(Y1));
        t.putFloat("Z1", this.entityData.get(Z1));
        t.putFloat("AX", this.entityData.get(AX));
        t.putFloat("AY", this.entityData.get(AY));
        t.putFloat("AZ", this.entityData.get(AZ));
        t.putInt("Tier", this.entityData.get(TIER));
        t.putFloat("Hp", this.entityData.get(HP));
        t.putBoolean("Open", this.entityData.get(OPEN));
        t.putBoolean("Window", this.entityData.get(WINDOW));
        t.putBoolean("Locked", this.entityData.get(LOCKED));
        t.putString("Code", this.code);
        net.minecraft.nbt.ListTag al = new net.minecraft.nbt.ListTag();
        for (UUID u : this.authorised) {
            al.add(net.minecraft.nbt.NbtUtils.createUUID(u));
        }
        t.put("Auth", al);
        if (this.kind() == BuildPiece.CHEST) {
            t.put("Items", this.chest.createTag());
        }
        if (this.kind() == BuildPiece.FURNACE) {
            t.put("FItems", this.furnace.createTag());
            t.putBoolean("FOn", this.entityData.get(FURN_ON));
            t.putIntArray("FProg", this.furnaceProgress);
            t.putInt("FBurn", this.furnaceBurn);
        }
        t.putLong("LastHit", this.lastHit);
        t.putLong("Group", this.group);
        if (this.owner != null) {
            t.putUUID("Owner", this.owner);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        // a ladder is climbed, not walked into
        return this.kind() != BuildPiece.LADDER && this.kind() != BuildPiece.SLEEPING_BAG;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
