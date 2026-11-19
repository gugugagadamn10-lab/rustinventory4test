package com.rustinv;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Trees of the pack: registry, tool values, commands (/rusttrees ...), the eraser item that removes the old (vanilla)
 * trees and the logic that makes the new ones grow back.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TreeSystem {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,
            RustInventoryMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS,
            RustInventoryMod.MODID);
    public static final RegistryObject<EntityType<TreeEntity>> TREE = ENTITIES.register("tree",
            () -> EntityType.Builder.<TreeEntity>of(TreeEntity::new, MobCategory.MISC).sized(1.0F, 1.0F)
                    .clientTrackingRange(7).updateInterval(40).setShouldReceiveVelocityUpdates(false).fireImmune()
                    .build("rustinventory:tree"));
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,
            RustInventoryMod.MODID);
    /** the event ids must be the keys of sounds.json */
    public static final RegistryObject<SoundEvent> TREE_HIT = SOUNDS.register("tree.hit",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "tree.hit")));
    public static final RegistryObject<SoundEvent> TREE_FALL = SOUNDS.register("tree.fall",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "tree.fall")));
    public static final RegistryObject<SoundEvent> SATCHEL_BOOM = SOUNDS.register("satchel.boom",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "satchel.boom")));
    public static final RegistryObject<SoundEvent> SATCHEL_TICK = SOUNDS.register("satchel.tick",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "satchel.tick")));
    public static final RegistryObject<SoundEvent> SATCHEL_STICK = SOUNDS.register("satchel.stick",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "satchel.stick")));
    public static final RegistryObject<SoundEvent> AXE_SWING = SOUNDS.register("axe.swing",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "axe.swing")));
    public static final RegistryObject<SoundEvent> ROCKET_BOOM = SOUNDS.register("rocket.boom",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "rocket.boom")));
    /** footstep sounds (one event per material group, the files step_<group>1..N are picked at random); +10 blocks range */
    public static final String[] STEP_GROUPS = {"grass", "gravel", "sand", "stone", "wood", "cloth"};
    public static final java.util.List<RegistryObject<SoundEvent>> STEPS = new java.util.ArrayList<>();
    static {
        for (String g : STEP_GROUPS) {
            STEPS.add(SOUNDS.register("step." + g, () -> SoundEvent.createFixedRangeEvent(
                    new ResourceLocation(RustInventoryMod.MODID, "step." + g), 26.0F)));
        }
    }
    public static final RegistryObject<SoundEvent> BUILD_PLACE = SOUNDS.register("build.place",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID, "build.place")));
    public static final RegistryObject<Item> ERASER = ITEMS.register("tree_eraser",
            () -> new Eraser(new Item.Properties().stacksTo(1)));

    /** percent of the trees that exist; set from the saved settings and by /rusttrees density */
    public static volatile int density = 100;

    private static int serverTicks;

    private TreeSystem() {
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(TreeSystem::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(ERASER);
        }
    }

    // ---------------------------------------------------------------------------------------------- tools
    /** hit points taken from the tree and wood given by one hit */
    public record ToolStat(float damage, int yield) {
    }

    /** the tools that fell trees (rock = wooden pickaxe, ice pick = netherite pickaxe, salvaged axe = netherite axe) */
    public static ToolStat toolOf(ItemStack st) {
        if (st.isEmpty()) {
            return null;
        }
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(st.getItem());
        if (k == null || !k.getNamespace().equals("minecraft")) {
            return null;
        }
        return switch (k.getPath()) {
            case "wooden_pickaxe" -> new ToolStat(8.0F, 18);
            case "stone_pickaxe" -> new ToolStat(8.0F, 20);
            case "iron_pickaxe" -> new ToolStat(9.0F, 22);
            case "netherite_pickaxe" -> new ToolStat(9.0F, 25);
            case "wooden_axe" -> new ToolStat(10.0F, 28);
            case "stone_axe" -> new ToolStat(12.0F, 40);
            case "iron_axe" -> new ToolStat(18.0F, 75);
            case "netherite_axe" -> new ToolStat(22.0F, 100);
            default -> null;
        };
    }

    // ---------------------------------------------------------------------------------------------- planting
    public static TreeEntity plant(ServerLevel level, double x, double y, double z, int variant, int rot, int slot) {
        if (TreeTypes.get(variant) == null) {
            return null;
        }
        for (TreeEntity o : level.getEntitiesOfClass(TreeEntity.class,
                new net.minecraft.world.phys.AABB(x - 0.6D, y - 1.0D, z - 0.6D, x + 0.6D, y + 2.0D, z + 0.6D))) {
            if (o.standing()) {
                return null; // already a tree here
            }
        }
        TreeEntity e = new TreeEntity(TREE.get(), level);
        e.setPos(x, y, z);
        e.init(variant, rot, slot);
        level.addFreshEntity(e);
        return e;
    }

    /** a felled tree grows back later */
    static void addPending(TreeEntity e) {
        if (!(e.level() instanceof ServerLevel sl)) {
            return;
        }
        TreeData d = TreeData.get(sl.getServer());
        if (d.respawnMinutes <= 0) {
            return;
        }
        d.pending.add(new TreeData.Pending(sl.dimension().location().toString(), e.getX(), e.getY(), e.getZ(),
                e.variant(), e.slot(), sl.getGameTime() + d.respawnMinutes * 1200L));
        d.setDirty();
    }

    private static void processRespawns(MinecraftServer server) {
        TreeData d = TreeData.get(server);
        if (d.pending.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        List<TreeData.Pending> done = new ArrayList<>();
        for (TreeData.Pending p : d.pending) {
            if (p.at() > now) {
                continue;
            }
            ServerLevel lv = server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(p.dim())));
            if (lv == null) {
                done.add(p);
                continue;
            }
            BlockPos bp = BlockPos.containing(p.x(), p.y(), p.z());
            if (!lv.isLoaded(bp)) {
                continue; // wait until somebody comes close
            }
            boolean near = false;
            for (ServerPlayer pl : lv.players()) {
                if (pl.distanceToSqr(p.x(), p.y(), p.z()) < 36.0D) {
                    near = true;
                    break;
                }
            }
            if (near) {
                continue;
            }
            plant(lv, p.x(), p.y(), p.z(), p.variant(), lv.random.nextInt(4), p.slot());
            done.add(p);
        }
        if (!done.isEmpty()) {
            d.pending.removeAll(done);
            d.setDirty();
        }
    }

    // ---------------------------------------------------------------------------------------------- old trees
    private static boolean naturalLeaf(BlockState s) {
        Block b = s.getBlock();
        return (b == Blocks.OAK_LEAVES || b == Blocks.BIRCH_LEAVES || b == Blocks.SPRUCE_LEAVES)
                && !s.getValue(LeavesBlock.PERSISTENT);
    }

    /** oak, birch or spruce wood / log (also stripped): 1 oak, 2 birch, 3 spruce, 0 = something else */
    private static int logSpecies(BlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.OAK_LOG || b == Blocks.OAK_WOOD || b == Blocks.STRIPPED_OAK_LOG
                || b == Blocks.STRIPPED_OAK_WOOD) {
            return 1;
        }
        if (b == Blocks.BIRCH_LOG || b == Blocks.BIRCH_WOOD || b == Blocks.STRIPPED_BIRCH_LOG
                || b == Blocks.STRIPPED_BIRCH_WOOD) {
            return 2;
        }
        if (b == Blocks.SPRUCE_LOG || b == Blocks.SPRUCE_WOOD || b == Blocks.STRIPPED_SPRUCE_LOG
                || b == Blocks.STRIPPED_SPRUCE_WOOD) {
            return 3;
        }
        return 0;
    }

    private static final int MAX_CLUSTER = 400;

    /**
     * Removes the old trees (natural oak / birch / spruce leaves and the logs that belong to them) in the columns
     * x0..x1, z0..z1 (the "core") and, when replace is set, plants one new tree per removed tree.
     * Logs are looked for margin blocks around the core as well, a tree counts when its base lies in the core.
     * Returns {leaves removed, logs removed, trees planted}.
     */
    public static int[] erase(ServerLevel lv, int x0, int x1, int z0, int z1, int margin, boolean replace) {
        Map<Long, Integer> logs = new HashMap<>();
        Set<Long> leavesAll = new HashSet<>();
        List<BlockPos> leavesCore = new ArrayList<>();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int x = x0 - margin; x <= x1 + margin; x++) {
            for (int z = z0 - margin; z <= z1 + margin; z++) {
                if (!lv.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                boolean core = x >= x0 && x <= x1 && z >= z0 && z <= z1;
                int top = lv.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                int bottom = Math.max(lv.getMinBuildHeight(), top - 70);
                for (int y = top - 1; y >= bottom; y--) {
                    mp.set(x, y, z);
                    BlockState s = lv.getBlockState(mp);
                    if (s.isAir() || s.getBlock() == Blocks.VINE) {
                        continue;
                    }
                    if (naturalLeaf(s)) {
                        leavesAll.add(mp.asLong());
                        if (core) {
                            leavesCore.add(mp.immutable());
                        }
                    } else {
                        int sp = logSpecies(s);
                        if (sp != 0) {
                            logs.put(mp.asLong(), sp);
                        } else {
                            break; // the ground
                        }
                    }
                }
            }
        }
        Set<Long> visited = new HashSet<>();
        List<BlockPos> removeLogs = new ArrayList<>();
        List<double[]> plants = new ArrayList<>();
        for (long start : new ArrayList<>(logs.keySet())) {
            if (visited.contains(start) || !touchesLeaf(start, leavesAll)) {
                continue;
            }
            List<Long> cluster = new ArrayList<>();
            ArrayDeque<Long> queue = new ArrayDeque<>();
            queue.add(start);
            visited.add(start);
            while (!queue.isEmpty()) {
                long c = queue.poll();
                cluster.add(c);
                BlockPos cp = BlockPos.of(c);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            long n = BlockPos.asLong(cp.getX() + dx, cp.getY() + dy, cp.getZ() + dz);
                            if (logs.containsKey(n) && visited.add(n)) {
                                queue.add(n);
                            }
                        }
                    }
                }
            }
            if (cluster.size() > MAX_CLUSTER) {
                continue; // a building, not a tree
            }
            int minY = Integer.MAX_VALUE;
            for (long c : cluster) {
                minY = Math.min(minY, BlockPos.getY(c));
            }
            double sx = 0;
            double sz = 0;
            int n = 0;
            int species = 1;
            for (long c : cluster) {
                if (BlockPos.getY(c) == minY) {
                    sx += BlockPos.getX(c) + 0.5D;
                    sz += BlockPos.getZ(c) + 0.5D;
                    n++;
                    species = logs.get(c);
                }
            }
            double bx = sx / n;
            double bz = sz / n;
            if (bx < x0 || bx >= x1 + 1 || bz < z0 || bz >= z1 + 1) {
                continue; // belongs to a neighbour area
            }
            for (long c : cluster) {
                removeLogs.add(BlockPos.of(c));
            }
            if (replace && cluster.size() >= 3) {
                plants.add(new double[] {bx, minY, bz, species});
            }
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : leavesCore) {
            lv.setBlock(p, air, 2 | 16 | 32);
        }
        for (BlockPos p : removeLogs) {
            lv.setBlock(p, air, 2 | 16 | 32);
        }
        int planted = 0;
        RandomSource rnd = lv.random;
        for (double[] p : plants) {
            String sp = p[3] == 2 ? "birch" : (p[3] == 3 ? "spruce" : "oak");
            int v = TreeTypes.pick(sp, rnd);
            if (v >= 0 && plant(lv, p[0], p[1], p[2], v, rnd.nextInt(4), rnd.nextInt(100)) != null) {
                planted++;
            }
        }
        return new int[] {leavesCore.size(), removeLogs.size(), planted};
    }

    private static boolean touchesLeaf(long log, Set<Long> leaves) {
        BlockPos p = BlockPos.of(log);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (leaves.contains(BlockPos.asLong(p.getX() + dx, p.getY() + dy, p.getZ() + dz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void autoConvert(MinecraftServer server, TreeData d) {
        for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
            ServerLevel lv = pl.serverLevel();
            if (!lv.dimension().equals(Level.OVERWORLD)) {
                continue;
            }
            int pcx = pl.chunkPosition().x;
            int pcz = pl.chunkPosition().z;
            boolean found = false;
            for (int r = 0; r <= 4 && !found; r++) {
                for (int dx = -r; dx <= r && !found; dx++) {
                    for (int dz = -r; dz <= r && !found; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue;
                        }
                        int cx = pcx + dx;
                        int cz = pcz + dz;
                        long key = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
                        if (d.processed.contains(key) || !neighboursLoaded(lv, cx, cz)) {
                            continue;
                        }
                        d.processed.add(key);
                        d.setDirty();
                        erase(lv, cx << 4, (cx << 4) + 15, cz << 4, (cz << 4) + 15, 6, true);
                        found = true;
                    }
                }
            }
        }
    }

    private static boolean neighboursLoaded(ServerLevel lv, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!lv.hasChunk(cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------- events
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        density = TreeData.get(e.getServer()).density;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        serverTicks++;
        MinecraftServer server = e.getServer();
        if (serverTicks % 100 == 0) {
            processRespawns(server);
        }
        if (serverTicks % 10 == 5) {
            TreeData d = TreeData.get(server);
            if (d.auto) {
                autoConvert(server, d);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- commands
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        var root = Commands.literal("rusttrees").requires(s -> s.hasPermission(2));
        root.then(Commands.literal("density").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                .executes(c -> {
                    int v = IntegerArgumentType.getInteger(c, "percent");
                    TreeData d = TreeData.get(c.getSource().getServer());
                    d.density = v;
                    d.setDirty();
                    density = v;
                    c.getSource().sendSuccess(() -> Component.literal("Деревьев: " + v + "% (остальные скрыты)"), true);
                    return v;
                })));
        root.then(Commands.literal("respawn").then(Commands.argument("minutes", IntegerArgumentType.integer(0, 10000))
                .executes(c -> {
                    int v = IntegerArgumentType.getInteger(c, "minutes");
                    TreeData d = TreeData.get(c.getSource().getServer());
                    d.respawnMinutes = v;
                    d.setDirty();
                    c.getSource().sendSuccess(() -> Component.literal(v == 0 ? "Срубленные деревья не вырастают"
                            : "Срубленное дерево вырастет через " + v + " мин"), true);
                    return v;
                })));
        root.then(Commands.literal("radius").then(Commands.argument("blocks", IntegerArgumentType.integer(4, 96))
                .executes(c -> {
                    int v = IntegerArgumentType.getInteger(c, "blocks");
                    TreeData d = TreeData.get(c.getSource().getServer());
                    d.eraseRadius = v;
                    d.setDirty();
                    c.getSource().sendSuccess(() -> Component.literal("Радиус очистителя: " + v), true);
                    return v;
                })));
        root.then(Commands.literal("auto").then(Commands.literal("on").executes(c -> setAuto(c.getSource(), true)))
                .then(Commands.literal("off").executes(c -> setAuto(c.getSource(), false))));
        root.then(Commands.literal("plant").executes(c -> plantCmd(c.getSource(), null))
                .then(Commands.argument("type", StringArgumentType.word()).suggests((c, b) -> {
                    List<String> ids = new ArrayList<>(List.of("oak", "birch", "spruce", "palm"));
                    for (TreeTypes.Type t : TreeTypes.all()) {
                        ids.add(t.id);
                    }
                    return SharedSuggestionProvider.suggest(ids, b);
                }).executes(c -> plantCmd(c.getSource(), StringArgumentType.getString(c, "type")))));
        root.then(Commands.literal("erase").then(Commands.argument("radius", IntegerArgumentType.integer(4, 96))
                .executes(c -> eraseCmd(c.getSource(), IntegerArgumentType.getInteger(c, "radius"), true))
                .then(Commands.literal("replace").executes(
                        c -> eraseCmd(c.getSource(), IntegerArgumentType.getInteger(c, "radius"), true)))
                .then(Commands.literal("remove").executes(
                        c -> eraseCmd(c.getSource(), IntegerArgumentType.getInteger(c, "radius"), false)))));
        root.then(Commands.literal("purge").executes(c -> {
            int n = 0;
            for (ServerLevel lv : c.getSource().getServer().getAllLevels()) {
                List<Entity> all = new ArrayList<>();
                for (Entity en : lv.getAllEntities()) {
                    if (en instanceof TreeEntity) {
                        all.add(en);
                    }
                }
                for (Entity en : all) {
                    en.discard();
                    n++;
                }
            }
            int f = n;
            TreeData d = TreeData.get(c.getSource().getServer());
            d.pending.clear();
            d.setDirty();
            c.getSource().sendSuccess(() -> Component.literal("Удалено деревьев: " + f), true);
            return f;
        }));
        root.then(Commands.literal("info").executes(c -> {
            TreeData d = TreeData.get(c.getSource().getServer());
            int n = 0;
            int hidden = 0;
            for (ServerLevel lv : c.getSource().getServer().getAllLevels()) {
                for (Entity en : lv.getAllEntities()) {
                    if (en instanceof TreeEntity t && t.standing()) {
                        n++;
                        if (!t.isTreeActive()) {
                            hidden++;
                        }
                    }
                }
            }
            String msg = "Деревьев загружено: " + n + " (скрыто: " + hidden + "), плотность " + d.density
                    + "%, возрождение " + d.respawnMinutes + " мин, ждут возрождения " + d.pending.size()
                    + ", авто-замена " + (d.auto ? "вкл" : "выкл") + " (чанков: " + d.processed.size()
                    + "), радиус очистителя " + d.eraseRadius;
            c.getSource().sendSuccess(() -> Component.literal(msg), false);
            return n;
        }));
        e.getDispatcher().register(root);
    }

    private static int setAuto(CommandSourceStack src, boolean on) {
        TreeData d = TreeData.get(src.getServer());
        d.auto = on;
        d.setDirty();
        src.sendSuccess(() -> Component.literal(on ? "Старые деревья в новых чанках заменяются автоматически"
                : "Автоматическая замена выключена"), true);
        return 1;
    }

    private static int plantCmd(CommandSourceStack src, String type) {
        try {
            ServerPlayer p = src.getPlayerOrException();
            ServerLevel lv = p.serverLevel();
            RandomSource rnd = lv.random;
            int v;
            if (type == null) {
                String[] sp = {"oak", "birch", "spruce"};
                v = TreeTypes.pick(sp[rnd.nextInt(sp.length)], rnd);
            } else {
                v = TreeTypes.indexOf(type);
                if (v < 0) {
                    v = TreeTypes.pick(type, rnd);
                }
            }
            if (v < 0) {
                src.sendFailure(Component.literal("Нет такого дерева: " + type));
                return 0;
            }
            Vec3 look = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(3.0D));
            TreeEntity t = plant(lv, Math.floor(look.x) + 0.5D, Math.floor(p.getY()), Math.floor(look.z) + 0.5D, v,
                    rnd.nextInt(4), rnd.nextInt(100));
            if (t == null) {
                src.sendFailure(Component.literal("Здесь уже стоит дерево"));
                return 0;
            }
            src.sendSuccess(() -> Component.literal("Дерево посажено"), false);
            return 1;
        } catch (Exception ex) {
            src.sendFailure(Component.literal("Команду может выполнить только игрок"));
            return 0;
        }
    }

    private static int eraseCmd(CommandSourceStack src, int radius, boolean replace) {
        try {
            ServerPlayer p = src.getPlayerOrException();
            int[] r = doErase(p, radius, replace);
            src.sendSuccess(() -> Component.literal(describe(r, replace)), true);
            return r[1];
        } catch (Exception ex) {
            src.sendFailure(Component.literal("Команду может выполнить только игрок"));
            return 0;
        }
    }

    private static int[] doErase(ServerPlayer p, int radius, boolean replace) {
        int px = p.blockPosition().getX();
        int pz = p.blockPosition().getZ();
        return erase(p.serverLevel(), px - radius, px + radius, pz - radius, pz + radius, 0, replace);
    }

    private static String describe(int[] r, boolean replace) {
        return "Убрано листьев: " + r[0] + ", брёвен: " + r[1] + (replace ? ", новых деревьев: " + r[2] : "");
    }

    // ---------------------------------------------------------------------------------------------- the eraser
    /** Right click removes the old trees around you. Sneak + right click switches between "replace" and "only remove". */
    public static final class Eraser extends Item {
        public Eraser(Properties p) {
            super(p);
        }

        @Override
        public Component getName(ItemStack stack) {
            return Component.translatableWithFallback("item.rustinventory.tree_eraser", "Очиститель деревьев");
        }

        private static boolean replaceMode(ItemStack st) {
            return !st.hasTag() || !st.getTag().contains("Remove") || !st.getTag().getBoolean("Remove");
        }

        @Override
        public void appendHoverText(ItemStack st, Level lv, List<Component> tip, TooltipFlag f) {
            tip.add(Component.literal(replaceMode(st) ? "Режим: убирает старые деревья и сажает новые"
                    : "Режим: только убирает старые деревья").withStyle(net.minecraft.ChatFormatting.GRAY));
            tip.add(Component.literal("ПКМ: очистить вокруг, Shift+ПКМ: сменить режим")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
            ItemStack st = p.getItemInHand(hand);
            if (level.isClientSide || !(p instanceof ServerPlayer sp)) {
                return InteractionResultHolder.sidedSuccess(st, level.isClientSide());
            }
            if (!sp.hasPermissions(2)) {
                sp.displayClientMessage(Component.literal("Только для операторов"), true);
                return InteractionResultHolder.fail(st);
            }
            if (sp.isShiftKeyDown()) {
                boolean remove = replaceMode(st);
                st.getOrCreateTag().putBoolean("Remove", remove);
                sp.displayClientMessage(Component.literal(remove ? "Режим: только убирать старые деревья"
                        : "Режим: убирать старые деревья и сажать новые"), true);
                return InteractionResultHolder.success(st);
            }
            TreeData d = TreeData.get(sp.getServer());
            boolean replace = replaceMode(st);
            int[] r = doErase(sp, d.eraseRadius, replace);
            sp.displayClientMessage(Component.literal(describe(r, replace)), true);
            sp.getCooldowns().addCooldown(this, 40);
            return InteractionResultHolder.success(st);
        }
    }
}
