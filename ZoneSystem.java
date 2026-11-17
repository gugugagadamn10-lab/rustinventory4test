package com.rustinv;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Radiation zones and no-build zones.
 * Moderator wand: left click a block = point 1, right click = point 2 (needs op). Then:
 *   /rustzone create radiation <name> [per second]   or   /rustzone create nobuild <name>
 *   /rustzone remove <name>, /rustzone list, /rustzone wand
 * Radiation: stands in the zone -> the radiation level rises; below 500 it falls by itself outside the zone (or
 * with enough protection). The zone rate minus the worn protection points is what is gained per second. While the level is above 0 the player takes 1 HP every 5 seconds; a geiger sound plays in the zone.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ZoneSystem {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS,
            RustInventoryMod.MODID);
    public static final RegistryObject<Item> WAND = ITEMS.register("mod_wand",
            () -> new BuildSystem.NamedItem(new Item.Properties().stacksTo(1), "item.rustinventory.mod_wand",
                    "Палочка модератора"));
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,
            RustInventoryMod.MODID);
    public static final RegistryObject<SoundEvent> GEIGER = SOUNDS.register("radiation.geiger",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "radiation.geiger")));

    private static final String KEY = "rustinv_rad";
    private static final float DECAY_PER_SEC = 2.0F;
    private static final float KEEP_LIMIT = 500.0F;
    private static final float MAX_LEVEL = 1000.0F;

    private record Sel(String dim, BlockPos a, BlockPos b) {
    }

    private static final Map<UUID, Sel> SELECTION = new HashMap<>();

    private ZoneSystem() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(ZoneSystem::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(WAND);
        }
    }

    private static String dimOf(ServerLevel l) {
        return l.dimension().location().toString();
    }

    private static boolean holdsWand(Player p) {
        return p.getMainHandItem().is(WAND.get());
    }

    // ---------------------------------------------------------------- wand
    private static void select(ServerPlayer p, BlockPos pos, boolean first) {
        String dim = dimOf(p.serverLevel());
        Sel old = SELECTION.get(p.getUUID());
        BlockPos a = old != null && old.dim().equals(dim) ? old.a() : null;
        BlockPos b = old != null && old.dim().equals(dim) ? old.b() : null;
        if (first) {
            a = pos.immutable();
        } else {
            b = pos.immutable();
        }
        SELECTION.put(p.getUUID(), new Sel(dim, a, b));
        p.displayClientMessage(Component.literal((first ? "Точка 1: " : "Точка 2: ") + pos.getX() + " "
                + pos.getY() + " " + pos.getZ()), false);
    }

    @SubscribeEvent
    public static void onLeft(PlayerInteractEvent.LeftClickBlock e) {
        if (!holdsWand(e.getEntity())) {
            return;
        }
        e.setCanceled(true);
        if (e.getEntity() instanceof ServerPlayer p && p.hasPermissions(2)) {
            select(p, e.getPos(), true);
        }
    }

    @SubscribeEvent
    public static void onRight(PlayerInteractEvent.RightClickBlock e) {
        if (!holdsWand(e.getEntity())) {
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && e.getEntity() instanceof ServerPlayer p
                && p.hasPermissions(2)) {
            select(p, e.getPos(), false);
        }
    }

    // ---------------------------------------------------------------- commands
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        var root = Commands.literal("rustzone").requires(s -> s.hasPermission(2));
        for (String type : new String[] {ZoneRegistry.RADIATION, ZoneRegistry.NOBUILD}) {
            root.then(Commands.literal("create").then(Commands.literal(type)
                    .then(Commands.argument("name", StringArgumentType.word())
                            .executes(c -> create(c.getSource(), type, StringArgumentType.getString(c, "name"), 10.0F))
                            .then(Commands.argument("rate", FloatArgumentType.floatArg(0.1F, 1000.0F))
                                    .executes(c -> create(c.getSource(), type, StringArgumentType.getString(c, "name"),
                                            FloatArgumentType.getFloat(c, "rate")))))));
        }
        root.then(Commands.literal("remove").then(Commands.argument("name", StringArgumentType.word())
                .executes(c -> {
                    boolean ok = ZoneRegistry.get(c.getSource().getServer())
                            .remove(StringArgumentType.getString(c, "name"));
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Зона удалена" : "Такой зоны нет"), true);
                    return ok ? 1 : 0;
                })));
        root.then(Commands.literal("list").executes(c -> {
            var all = ZoneRegistry.get(c.getSource().getServer()).all();
            if (all.isEmpty()) {
                c.getSource().sendSuccess(() -> Component.literal("Зон нет"), false);
            }
            for (ZoneRegistry.Zone z : all) {
                String line = z.name + " [" + (z.type.equals(ZoneRegistry.RADIATION) ? "радиация " + z.intensity
                        + "/с" : "без строительства") + "] " + z.x0 + " " + z.y0 + " " + z.z0 + " .. " + z.x1 + " "
                        + z.y1 + " " + z.z1;
                c.getSource().sendSuccess(() -> Component.literal(line), false);
            }
            return all.size();
        }));
        root.then(Commands.literal("wand").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (!p.getInventory().add(new ItemStack(WAND.get()))) {
                p.drop(new ItemStack(WAND.get()), false);
            }
            return 1;
        }));
        e.getDispatcher().register(root);
    }

    private static int create(CommandSourceStack src, String type, String name, float rate) {
        try {
            ServerPlayer p = src.getPlayerOrException();
            Sel s = SELECTION.get(p.getUUID());
            if (s == null || s.a() == null || s.b() == null || !s.dim().equals(dimOf(p.serverLevel()))) {
                src.sendFailure(Component.literal("Сначала отметь обе точки палочкой модератора (ЛКМ и ПКМ)"));
                return 0;
            }
            BlockPos a = s.a();
            BlockPos b = s.b();
            ZoneRegistry.get(src.getServer()).add(new ZoneRegistry.Zone(name, type, s.dim(), a.getX(), a.getY(),
                    a.getZ(), b.getX(), b.getY(), b.getZ(), rate));
            src.sendSuccess(() -> Component.literal("Зона \"" + name + "\" создана ("
                    + (type.equals(ZoneRegistry.RADIATION) ? "радиация" : "без строительства") + ")"), true);
            return 1;
        } catch (Exception ex) {
            src.sendFailure(Component.literal("Команду может выполнить только игрок"));
            return 0;
        }
    }

    // ---------------------------------------------------------------- no build
    private static boolean mayBuild(Player p) {
        return p.hasPermissions(2) && p.isCreative();
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel l && !mayBuild(e.getPlayer())
                && ZoneRegistry.get(l.getServer()).noBuildAt(dimOf(l), e.getPos())) {
            e.setCanceled(true);
            e.getPlayer().displayClientMessage(Component.literal("Здесь нельзя строить"), true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel l && e.getEntity() instanceof Player p && !mayBuild(p)
                && ZoneRegistry.get(l.getServer()).noBuildAt(dimOf(l), e.getPos())) {
            e.setCanceled(true);
            p.displayClientMessage(Component.literal("Здесь нельзя строить"), true);
        }
    }

    // ---------------------------------------------------------------- radiation
    /** radiation protection points of every clothing item (Rust style: a zone of N rads is harmless with N points) */
    private static final Map<String, Integer> RAD = new HashMap<>();

    static {
        String[][] t = {
                {"bandana", "3"}, {"boots", "3"}, {"wooden_gloves", "4"}, {"hide_gloves", "4"},
                {"rioter_helmet", "5"}, {"wooden_helmet", "2"}, {"wooden_chest", "5"}, {"wooden_legs", "5"},
                {"hide_poncho", "8"}, {"burlap_headwrap", "2"}, {"burlap_shirt", "2"}, {"burlap_pants", "2"},
                {"burlap_boots", "2"}, {"hand_wraps", "1"}, {"hoodie", "8"}, {"coffee_helmet", "5"},
                {"work_pants", "5"}, {"hide_pants", "2"}, {"wolf_hat", "6"}, {"tshirt", "3"},
                {"heavy_leggings", "7"}, {"heavy_helmet", "7"}, {"heavy_chestplate", "7"}};
        for (String[] r : t) {
            RAD.put(RustInventoryMod.MODID + ":" + r[0], Integer.parseInt(r[1]));
        }
        RAD.put("minecraft:leather_boots", 3);
    }

    /** radiation protection points of one item */
    public static int radiationOf(ItemStack st) {
        if (st.isEmpty()) {
            return 0;
        }
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(st.getItem());
        return k == null ? 0 : RAD.getOrDefault(k.toString(), 0);
    }

    /** protection points of the worn clothing; seg = only that body segment, null = everything */
    public static int protection(Player p, WearSlot.Segment seg) {
        int v = 0;
        var slots = p.inventoryMenu.slots;
        for (int i = 0; i < slots.size(); i++) {
            WearSlot w = WearSlot.byMenuIndex(i);
            if (w != null || (i >= 5 && i <= 8) || i >= 46) {
                if (seg != null && (w == null || w.segment() != seg)) {
                    continue;
                }
                v += radiationOf(slots.get(i).getItem());
            }
        }
        return v;
    }

    public static int protection(Player p) {
        return protection(p, null);
    }

    public static float level(Player p) {
        return p.getPersistentData().getFloat(KEY);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.isSpectator()
                || !p.isAlive()) {
            return;
        }
        ServerLevel lv = p.serverLevel();
        ZoneRegistry reg = ZoneRegistry.get(lv.getServer());
        if (reg.all().isEmpty() && level(p) <= 0.0F) {
            return;
        }
        ZoneRegistry.Zone z = reg.radiationAt(dimOf(lv), p.getX(), p.getY() + 0.9D, p.getZ());
        CompoundTag d = p.getPersistentData();
        float lvl = d.getFloat(KEY);
        if (z != null && p.tickCount % 60 == 0) {
            p.playNotifySound(GEIGER.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        if (p.tickCount % 20 == 0) {
            float gain = z != null ? z.intensity - protection(p) : 0.0F;
            if (gain > 0.0F) {
                lvl = Math.min(MAX_LEVEL, lvl + gain);
            } else if (lvl < KEEP_LIMIT) {
                lvl = Math.max(0.0F, lvl - DECAY_PER_SEC);
            }
            if (lvl <= 0.0F) {
                d.remove(KEY);
            } else {
                d.putFloat(KEY, lvl);
            }
            RadNet.sync(p, Math.round(lvl));
        }
        if (lvl >= 1.0F && p.tickCount % 100 == 0) {
            p.hurt(lv.damageSources().magic(), 1.0F);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        e.getEntity().getPersistentData().remove(KEY);
        if (e.getEntity() instanceof ServerPlayer sp) {
            RadNet.sync(sp, 0);
        }
    }
}
