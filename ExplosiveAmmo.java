package com.rustinv;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Explosive rounds for JEG guns that use jeg:rifle_ammo.
 *  - the patched JEG (Gun.isAmmo) accepts this item as rifle ammo, so normal reloading works;
 *  - we count how many explosive rounds ended up in the magazine (gun NBT "RustExpl");
 *  - such a bullet is marked when it is fired, and on its hit a BlastEntity (the explosion) is spawned.
 * Everything that touches JEG goes through reflection, so the mod still works without JEG.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ExplosiveAmmo {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RustInventoryMod.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RustInventoryMod.MODID);

    public static final RegistryObject<Item> AMMO = ITEMS.register("explosive_ammo",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<EntityType<BlastEntity>> BLAST = ENTITIES.register("explosive_blast",
            () -> EntityType.Builder.<BlastEntity>of(BlastEntity::new, MobCategory.MISC).sized(0.5F, 0.5F)
                    .clientTrackingRange(8).updateInterval(1).fireImmune().noSave()
                    .build("rustinventory:explosive_blast"));

    static final String FLAG = "rust_explosive";
    private static final String LOADED = "RustExpl";
    private static final String PROJECTILE_CLASS = "ttv.migami.jeg.entity.projectile.ProjectileEntity";
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("RustInventory");

    private static final Map<Class<?>, Boolean> IS_PROJECTILE = new ConcurrentHashMap<>();
    private static Method getShooter;
    /** per player: {selected slot, AmmoCount seen last tick, explosive items in inventory last tick} */
    private static final Map<Player, int[]> SEEN = new WeakHashMap<>();

    private ExplosiveAmmo() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(ExplosiveAmmo::addToTab);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(ExplosiveAmmo::hookJegHit));
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) {
            e.accept(AMMO);
        }
    }

    // ---------------------------------------------------------------- called by the patched JEG (reflection)

    /** Gun.isAmmo(stack, projectileItemId): our round counts as rifle ammo. */
    public static boolean accepts(Object stack, Object id) {
        return stack instanceof ItemStack s && !s.isEmpty() && s.is(AMMO.get()) && id != null
                && "jeg:rifle_ammo".equals(id.toString());
    }

    // ---------------------------------------------------------------- magazine bookkeeping (server)

    private static boolean isJegGun(ItemStack s) {
        if (s.isEmpty() || !s.hasTag() || !s.getTag().contains("AmmoCount")) {
            return false;
        }
        var key = ForgeRegistries.ITEMS.getKey(s.getItem());
        return key != null && "jeg".equals(key.getNamespace());
    }

    private static int explosiveInInventory(Player p) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(AMMO.get())) {
                n += s.getCount();
            }
        }
        return n;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.player.level().isClientSide) {
            return;
        }
        Player p = e.player;
        ItemStack gun = p.getMainHandItem();
        if (!isJegGun(gun)) {
            SEEN.remove(p);
            return;
        }
        CompoundTag t = gun.getTag();
        int cur = t.getInt("AmmoCount");
        int inv = explosiveInInventory(p);
        int slot = p.getInventory().selected;
        int[] seen = SEEN.get(p);
        if (seen == null || seen[0] != slot) {
            SEEN.put(p, new int[] {slot, cur, inv});
            return;
        }
        int expl = t.getInt(LOADED);
        int before = expl;
        if (cur > seen[1]) {
            // rounds were loaded: as many of them as explosive items disappeared from the inventory are explosive
            int used = Math.max(0, seen[2] - inv);
            expl += Math.min(cur - seen[1], used);
        }
        if (cur <= 0) {
            expl = 0;
        }
        expl = Math.min(expl, cur);
        if (expl != before) {
            t.putInt(LOADED, expl);
        }
        seen[1] = cur;
        seen[2] = inv;
    }

    // ---------------------------------------------------------------- firing: mark the bullet

    private static boolean isJegProjectile(Class<?> c) {
        return IS_PROJECTILE.computeIfAbsent(c, k -> {
            for (Class<?> x = k; x != null; x = x.getSuperclass()) {
                if (x.getName().equals(PROJECTILE_CLASS)) {
                    return true;
                }
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        Entity en = e.getEntity();
        if (e.getLevel().isClientSide || !isJegProjectile(en.getClass())) {
            return;
        }
        try {
            if (getShooter == null) {
                Class<?> c = en.getClass();
                while (c != null && !c.getName().equals(PROJECTILE_CLASS)) {
                    c = c.getSuperclass();
                }
                getShooter = c.getMethod("getShooter");
            }
            if (!(getShooter.invoke(en) instanceof Player p)) {
                return;
            }
            ItemStack gun = p.getMainHandItem();
            if (!gun.hasTag()) {
                return;
            }
            int expl = gun.getTag().getInt(LOADED);
            if (expl > 0) {
                en.getPersistentData().putBoolean(FLAG, true);
                gun.getTag().putInt(LOADED, expl - 1);
            }
        } catch (Throwable t) {
            LOG.error("explosive ammo: cannot read the shooter", t);
        }
    }

    // ---------------------------------------------------------------- hit: spawn the explosion

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void hookJegHit() {
        try {
            Class<?> evt = Class.forName("ttv.migami.jeg.event.GunProjectileHitEvent");
            Method gp = evt.getMethod("getProjectile");
            Method gr = evt.getMethod("getRayTrace");
            Consumer<Event> h = ev -> onHit(ev, gp, gr);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class) evt, (Consumer) h);
            LOG.info("Explosive ammo: hooked into JEG hit events");
        } catch (ClassNotFoundException ex) {
            LOG.info("Explosive ammo: JEG not found, only the item exists");
        } catch (Throwable t) {
            LOG.error("Explosive ammo: cannot hook JEG", t);
        }
    }

    /** an explosive round goes off at pos (also used when a round is stopped by a building piece) */
    static void detonate(Entity proj, Vec3 pos) {
        try {
            spawnBlast(proj, pos);
        } catch (Throwable t) {
            LOG.error("Explosive ammo: cannot spawn the explosion", t);
        }
    }

    private static void spawnBlast(Entity proj, Vec3 pos) throws Exception {
        Level level = proj.level();
        BlastEntity blast = new BlastEntity(BLAST.get(), level);
        blast.setPos(pos.x, pos.y, pos.z);
        Object shooter = getShooter == null ? null : getShooter.invoke(proj);
        blast.setOwner(shooter instanceof LivingEntity le ? le : null);
        level.addFreshEntity(blast);
    }

    private static void onHit(Event ev, Method gp, Method gr) {
        try {
            Entity proj = (Entity) gp.invoke(ev);
            if (proj == null || proj.level().isClientSide || !proj.getPersistentData().getBoolean(FLAG)) {
                return;
            }
            proj.getPersistentData().remove(FLAG);
            HitResult hit = (HitResult) gr.invoke(ev);
            Vec3 pos = hit.getLocation();
            if (hit instanceof BlockHitResult b) {
                pos = pos.add(b.getDirection().getStepX() * 0.3D, b.getDirection().getStepY() * 0.3D,
                        b.getDirection().getStepZ() * 0.3D);
            }
            spawnBlast(proj, pos);
            // raid damage to building pieces at the point of impact
            BuildRaid.bullet(proj.level(), hit.getLocation());
        } catch (Throwable t) {
            LOG.error("Explosive ammo: cannot spawn the explosion", t);
        }
    }
}
