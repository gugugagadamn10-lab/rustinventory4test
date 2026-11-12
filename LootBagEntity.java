package com.rustinv;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * What is left when a large box is destroyed with something inside: a bag with the loot. It lies there for 30 minutes
 * (and disappears with everything in it), or until it is emptied. Opens with the door key, like the box.
 */
public class LootBagEntity extends Entity {
    public static final String TITLE_KEY = "gui.rustinventory.loot_bag";
    /** 30 minutes */
    public static final int LIFE_TICKS = 30 * 60 * 20;

    private final SimpleContainer inv = new SimpleContainer(54);
    private int life;
    private boolean emptied;

    public LootBagEntity(EntityType<? extends LootBagEntity> type, Level level) {
        super(type, level);
        this.inv.addListener(c -> {
            if (c.isEmpty()) {
                this.emptied = true;
            }
        });
    }

    /** server side: put the contents of the destroyed box into the bag */
    public void fill(Container from) {
        for (int i = 0; i < from.getContainerSize() && i < this.inv.getContainerSize(); i++) {
            this.inv.setItem(i, from.getItem(i).copy());
        }
        this.emptied = false;
    }

    public SimpleContainer contents() {
        return this.inv;
    }

    public int lifeLeft() {
        return LIFE_TICKS - this.life;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.emptied || ++this.life >= LIFE_TICKS) {
            this.discard();
            return;
        }
        // falls if what it lay on is gone
        Vec3 m = this.getDeltaMovement();
        if (!this.onGround()) {
            m = m.add(0.0D, -0.04D, 0.0D);
        } else {
            m = new Vec3(0.0D, -0.01D, 0.0D);
        }
        this.setDeltaMovement(m);
        this.move(MoverType.SELF, m);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.98D));
    }

    /** the bag the player aims at (blocks and walls in front of it hide it), null: none */
    public static LootBagEntity aimed(Level level, Player p, double reach) {
        Vec3 eye = p.getEyePosition(1.0F);
        Vec3 end = eye.add(p.getViewVector(1.0F).scale(reach));
        double limit = reach * reach;
        var br = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (br.getType() == HitResult.Type.BLOCK) {
            limit = eye.distanceToSqr(br.getLocation());
        }
        BuildLogic.Hit wall = BuildLogic.raycast(level, p, reach);
        if (wall != null && wall.ent != null) {
            limit = Math.min(limit, eye.distanceToSqr(wall.pos));
        }
        LootBagEntity best = null;
        double bd = limit;
        for (LootBagEntity b : level.getEntitiesOfClass(LootBagEntity.class, new AABB(eye, end).inflate(1.0D))) {
            var hit = b.getBoundingBox().inflate(0.12D).clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < bd) {
                    bd = d;
                    best = b;
                }
            }
        }
        return best;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        this.inv.clearContent();
        if (t.contains("Items", 9)) {
            this.inv.fromTag(t.getList("Items", 10));
        }
        this.life = t.getInt("Life");
        this.emptied = false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.put("Items", this.inv.createTag());
        t.putInt("Life", this.life);
    }

    @Override
    public boolean isPickable() {
        return false;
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
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
