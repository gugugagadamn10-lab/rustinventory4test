package com.rustinv;

import com.google.common.collect.Multimap;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/**
 * Rust clothing: 7 slots. HEAD/CHEST/LEGS/FEET reuse the vanilla armor slots (so protection, durability and the
 * vanilla armor renderer keep working); FACE/TORSO/HANDS are 3 extra slots appended to the player inventory menu.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WearManager {
    private static final String TAG = "rustinv_wear";
    private static final UUID ARMOR_ID = UUID.fromString("5b0a3d1e-6c1a-4c55-9a0e-7a1d00000001");
    private static final UUID TOUGH_ID = UUID.fromString("5b0a3d1e-6c1a-4c55-9a0e-7a1d00000002");
    private static final UUID KB_ID = UUID.fromString("5b0a3d1e-6c1a-4c55-9a0e-7a1d00000003");
    private static Method addSlot;

    private WearManager() {
    }

    // ---------------------------------------------------------------- injection (both sides)

    public static boolean injected(Player p) {
        return p.inventoryMenu.slots.size() >= WearSlot.FIRST_EXTRA_MENU_INDEX + WearSlot.EXTRA_COUNT;
    }

    /** Safe to call many times. Must give the client and the server menu the same slot layout. */
    public static void inject(Player p) {
        AbstractContainerMenu m = p.inventoryMenu;
        if (m.slots.size() != WearSlot.FIRST_EXTRA_MENU_INDEX) {
            return; // already injected (or foreign menu layout)
        }
        try {
            // replace the 4 vanilla armor slots by slots that only take their own wear slot
            for (WearSlot w : new WearSlot[] {WearSlot.HEAD, WearSlot.CHEST, WearSlot.LEGS, WearSlot.FEET}) {
                int containerIndex = 39 - (w.menuIndex - 5); // Inventory armor: 36 feet .. 39 head
                Slot s = new WearSlotSlot(p, p.getInventory(), containerIndex, w);
                s.index = w.menuIndex;
                m.slots.set(w.menuIndex, s);
            }
            SimpleContainer c = new SimpleContainer(WearSlot.EXTRA_COUNT);
            if (p instanceof ServerPlayer sp) {
                load(sp, c);
                c.addListener(cont -> {
                    save(sp, c);
                    sync(sp);
                });
            }
            if (addSlot == null) {
                addSlot = ObfuscationReflectionHelper.findMethod(AbstractContainerMenu.class, "m_38897_", Slot.class);
            }
            for (WearSlot w : new WearSlot[] {WearSlot.FACE, WearSlot.TORSO, WearSlot.HANDS, WearSlot.PANTS}) {
                addSlot.invoke(m, new WearSlotSlot(p, c, w.extraIndex, w));
            }
        } catch (Exception e) {
            org.apache.logging.log4j.LogManager.getLogger("RustInventory").error("Wear slot injection failed", e);
        }
    }

    /** Item in a wear slot (works on both sides: reads the player's inventory menu). */
    public static ItemStack worn(Player p, WearSlot w) {
        if (w.menuIndex >= p.inventoryMenu.slots.size()) {
            return ItemStack.EMPTY;
        }
        return p.inventoryMenu.getSlot(w.menuIndex).getItem();
    }

    /** Armor points worn on one body segment (works on both sides). */
    public static int segmentArmor(Player p, WearSlot.Segment seg) {
        int sum = 0;
        for (WearSlot w : WearSlot.values()) {
            if (w.segment() == seg && worn(p, w).getItem() instanceof RustArmorItem r) {
                sum += r.armorPoints();
            }
        }
        return sum;
    }

    /** true if putting `incoming` into slot `target` clashes with something already worn. */
    public static boolean conflict(Player p, WearSlot target, ItemStack incoming) {
        if (target == null || incoming.isEmpty()) {
            return false;
        }
        for (WearSlot w : WearSlot.values()) {
            if (w == target) {
                continue;
            }
            ItemStack other = worn(p, w);
            if (!other.isEmpty() && other.getItem() == incoming.getItem()) {
                return true; // at most one item of each kind
            }
            if (other.getItem() instanceof RustArmorItem o && o.blockedSlots().contains(target)) {
                return true;
            }
            if (incoming.getItem() instanceof RustArmorItem i && i.blockedSlots().contains(w) && !other.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Where an item really goes: a second leg item goes to the free "under" leg slot. */
    public static WearSlot targetSlot(Player p, ItemStack st) {
        WearSlot s = WearSlot.of(st);
        if (s == WearSlot.LEGS && !worn(p, WearSlot.LEGS).isEmpty() && worn(p, WearSlot.PANTS).isEmpty()) {
            return WearSlot.PANTS;
        }
        return s;
    }

    public static SimpleContainer extras(Player p) {
        if (injected(p) && p.inventoryMenu.slots.get(WearSlot.FIRST_EXTRA_MENU_INDEX).container instanceof SimpleContainer c) {
            return c;
        }
        return null;
    }

    private static void load(ServerPlayer sp, SimpleContainer c) {
        if (sp.getPersistentData().contains(TAG, Tag.TAG_LIST)) {
            ListTag list = sp.getPersistentData().getList(TAG, Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(list.size(), WearSlot.EXTRA_COUNT); i++) {
                c.setItem(i, ItemStack.of(list.getCompound(i)));
            }
        }
    }

    private static void save(ServerPlayer sp, SimpleContainer c) {
        ListTag list = new ListTag();
        for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
            CompoundTag t = new CompoundTag();
            c.getItem(i).save(t);
            list.add(t);
        }
        sp.getPersistentData().put(TAG, list);
    }

    private static ItemStack[] stacks(Player p) {
        ItemStack[] st = new ItemStack[WearSlot.EXTRA_COUNT];
        SimpleContainer c = extras(p);
        for (int i = 0; i < st.length; i++) {
            st[i] = c == null ? ItemStack.EMPTY : c.getItem(i).copy();
        }
        return st;
    }

    private static void sync(ServerPlayer sp) {
        WearNet.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new WearNet.SyncPacket(sp.getId(), stacks(sp)));
    }

    private static void syncTo(ServerPlayer target, ServerPlayer viewer) {
        WearNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new WearNet.SyncPacket(target.getId(), stacks(target)));
    }

    /** Right click with a face/torso/hands item: put it into its own slot (swap with what is there). */
    public static void equipExtra(Player p, InteractionHand hand, WearSlot w) {
        SimpleContainer c = extras(p);
        if (c == null || !w.isExtra()) {
            return;
        }
        ItemStack held = p.getItemInHand(hand);
        if (conflict(p, w, held)) {
            return;
        }
        ItemStack old = c.getItem(w.extraIndex);
        c.setItem(w.extraIndex, held.split(1));
        if (!old.isEmpty()) {
            if (held.isEmpty()) {
                p.setItemInHand(hand, old);
            } else if (!p.getInventory().add(old)) {
                p.drop(old, false);
            }
        }
        if (held.getItem() instanceof ArmorItem ai) {
            p.level().playSound(null, p.blockPosition(), ai.getMaterial().getEquipSound(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    // ---------------------------------------------------------------- server events

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            inject(sp);
            sp.inventoryMenu.sendAllDataToRemote();
            sync(sp);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            inject(sp);
            sp.inventoryMenu.sendAllDataToRemote();
            sync(sp);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            inject(sp);
            sp.inventoryMenu.sendAllDataToRemote();
            sync(sp);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        Tag t = e.getOriginal().getPersistentData().get(TAG);
        if (t != null) {
            e.getEntity().getPersistentData().put(TAG, t.copy());
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer) {
            syncTo(target, viewer);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp
                && !sp.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            SimpleContainer c = extras(sp);
            if (c == null) {
                return;
            }
            for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
                ItemStack st = c.getItem(i);
                if (!st.isEmpty()) {
                    ItemEntity ie = new ItemEntity(sp.level(), sp.getX(), sp.getY(), sp.getZ(), st.copy());
                    ie.setDefaultPickUpDelay();
                    e.getDrops().add(ie);
                    c.setItem(i, ItemStack.EMPTY);
                }
            }
        }
    }

    /** Wear damage for the 3 extra slots (vanilla slots are handled by vanilla). */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        DamageSource src = e.getSource();
        if (src.is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;
        }
        SimpleContainer c = extras(sp);
        if (c == null) {
            return;
        }
        int dmg = Math.max(1, (int) (e.getAmount() / 4.0F));
        boolean changed = false;
        for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
            ItemStack st = c.getItem(i);
            if (!st.isEmpty() && st.isDamageableItem()) {
                st.hurtAndBreak(dmg, sp, p -> { });
                changed = true;
            }
        }
        if (changed) {
            for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
                if (c.getItem(i).isEmpty()) {
                    c.setItem(i, ItemStack.EMPTY);
                }
            }
            c.setChanged();
        }
    }

    /** Protection of the 3 extra slots is applied as attribute modifiers. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer sp) || sp.tickCount % 5 != 0) {
            return;
        }
        SimpleContainer c = extras(sp);
        if (c == null) {
            inject(sp);
            return;
        }
        double armor = 0;
        double tough = 0;
        double kb = 0;
        for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
            ItemStack st = c.getItem(i);
            if (st.getItem() instanceof ArmorItem ai) {
                Multimap<Attribute, AttributeModifier> mm = st.getAttributeModifiers(ai.getEquipmentSlot());
                for (AttributeModifier mod : mm.get(Attributes.ARMOR)) {
                    armor += mod.getAmount();
                }
                for (AttributeModifier mod : mm.get(Attributes.ARMOR_TOUGHNESS)) {
                    tough += mod.getAmount();
                }
                for (AttributeModifier mod : mm.get(Attributes.KNOCKBACK_RESISTANCE)) {
                    kb += mod.getAmount();
                }
            }
        }
        setMod(sp, Attributes.ARMOR, ARMOR_ID, armor);
        setMod(sp, Attributes.ARMOR_TOUGHNESS, TOUGH_ID, tough);
        setMod(sp, Attributes.KNOCKBACK_RESISTANCE, KB_ID, kb);
    }

    private static void setMod(ServerPlayer p, Attribute a, UUID id, double v) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) {
            return;
        }
        AttributeModifier ex = inst.getModifier(id);
        if (ex != null && ex.getAmount() == v) {
            return;
        }
        if (ex != null) {
            inst.removeModifier(id);
        }
        if (v != 0) {
            inst.addTransientModifier(new AttributeModifier(id, "rustinv_wear", v, AttributeModifier.Operation.ADDITION));
        }
    }
}
