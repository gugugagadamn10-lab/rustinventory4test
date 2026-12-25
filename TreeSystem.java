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
import net.minecraft.tags.BlockTags;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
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

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "trees"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** client to server: the player hit a block of this tree */
    public record Hit(int id) {
    }

    /** client to server: the player hit a log of an old (vanilla) tree with a tool */
    public record HitBlock(BlockPos pos) {
    }

    public static void register(IEventBus modBus) {
        CH.registerMessage(0, Hit.class, (m, b) -> b.writeVarInt(m.id()), b -> new Hit(b.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> handleHit(p, m.id()));
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(1, HitBlock.class, (m, b) -> b.writeBlockPos(m.pos()), b -> new HitBlock(b.readBlockPos()),
                (m, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    ctx.get().enqueueWork(() -> handleBlockHit(p, m.pos()));
                    ctx.get().setPacketHandled(true);
                });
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
    public record ToolStat(float damage, int yield, int cooldown) {
    }

    /** the tools that fell trees; cooldown in ticks (0 = none): the item gets it after every hit */
    public static ToolStat toolOf(ItemStack st) {
        if (st.isEmpty()) {
            return null;
        }
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(st.getItem());
        if (k == null) {
            return null;
        }
        if (k.getNamespace().equals("jeg") && k.getPath().equals("chainsaw")) {
            return new ToolStat(8.0F, 12, 0);
        }
        if (k.getNamespace().equals(RustInventoryMod.MODID) && k.getPath().equals("salvaged_axe")) {
            return new ToolStat(22.0F, 100, 25); // the salvaged axe: as the netherite one, 1.25 s
        }
        if (!k.getNamespace().equals("minecraft")) {
            return null;
        }
        return switch (k.getPath()) {
            case "wooden_pickaxe" -> new ToolStat(8.0F, 18, 26); // rock 1.3 s
            case "stone_pickaxe" -> new ToolStat(8.0F, 20, 18); // 0.9 s
            case "iron_pickaxe" -> new ToolStat(9.0F, 22, 30); // metal pickaxe 1.5 s
            case "netherite_pickaxe" -> new ToolStat(9.0F, 25, 25); // ice pick 1.25 s
            case "wooden_axe" -> new ToolStat(10.0F, 28, 26); // 1.3 s
            case "stone_axe" -> new ToolStat(12.0F, 40, 18); // 0.9 s
            case "iron_axe" -> new ToolStat(18.0F, 75, 18); // metal hatchet 0.9 s
            case "netherite_axe" -> new ToolStat(22.0F, 100, 25); // salvaged axe 1.25 s
            default -> null;
        };
    }

    /** true while the held tool is on cooldown (the hit is ignored); also puts the cooldown after a hit */
    public static boolean onCooldown(Player p, ToolStat st) {
        return st.cooldown() > 0 && p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem());
    }

    public static void startCooldown(Player p, ToolStat st) {
        if (st.cooldown() > 0) {
            p.getCooldowns().addCooldown(p.getMainHandItem().getItem(), st.cooldown());
        }
    }

    // ---------------------------------------------------------------------------------------------- planting
    public static TreeEntity plant(ServerLevel level, double x, double y, double z, int variant, int rot, int slot) {
        TreeTypes.Type ty = TreeTypes.get(variant);
        if (ty == null) {
            return null;
        }
        // the blocks of the model must sit exactly on the block grid
        double fx = ty.alignX(rot);
        double fz = ty.alignZ(rot);
        x = Math.round(x - fx) + fx;
        z = Math.round(z - fz) + fz;
        y = Math.floor(y + 0.01D);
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
        if (e.isTreeActive()) {
            e.setPlaced(placeTree(level, e));
        }
        return e;
    }

    // ---------------------------------------------------------------------------------------------- the blocks
    private static boolean allLoaded(ServerLevel lv, TreeEntity e) {
        int x0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z0 = Integer.MAX_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (long k : e.cells().keySet()) {
            int x = BlockPos.getX(k);
            int z = BlockPos.getZ(k);
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
        }
        if (x0 == Integer.MAX_VALUE) {
            return false;
        }
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!lv.hasChunk(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean freeFor(BlockState cur) {
        return cur.isAir() || cur.canBeReplaced() || cur.getBlock() instanceof LeavesBlock;
    }

    /** puts the blocks of the tree into the world; false = the chunks around are not loaded yet */
    public static boolean placeTree(ServerLevel lv, TreeEntity e) {
        TreeTypes.Type t = e.type();
        if (t == null || !allLoaded(lv, e)) {
            return false;
        }
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (var en : e.cells().entrySet()) {
            mp.set(en.getKey());
            BlockState st = t.stateOf(e.rot(), en.getValue());
            if (st == null) {
                continue;
            }
            BlockState cur = lv.getBlockState(mp);
            if (cur.getBlock() == st.getBlock() || freeFor(cur)) {
                lv.setBlock(mp, st, 2 | 16);
            }
        }
        return true;
    }

    /** takes the blocks of the tree away (only those that are still the tree's), optionally in a cloud of particles */
    public static void removeTree(ServerLevel lv, TreeEntity e, boolean particles) {
        TreeTypes.Type t = e.type();
        if (t == null) {
            return;
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        List<BlockPos> logs = new ArrayList<>();
        List<BlockPos> leaves = new ArrayList<>();
        List<BlockState> logSt = new ArrayList<>();
        List<BlockState> leafSt = new ArrayList<>();
        for (var en : e.cells().entrySet()) {
            mp.set(en.getKey());
            if (!lv.hasChunk(mp.getX() >> 4, mp.getZ() >> 4)) {
                continue;
            }
            BlockState st = t.stateOf(e.rot(), en.getValue());
            BlockState cur = lv.getBlockState(mp);
            if (st == null || cur.getBlock() != st.getBlock()) {
                continue;
            }
            lv.setBlock(mp, air, 2 | 16);
            if (particles) {
                if (t.isLeaf(en.getValue())) {
                    leaves.add(mp.immutable());
                    leafSt.add(cur);
                } else {
                    logs.add(mp.immutable());
                    logSt.add(cur);
                }
            }
        }
        if (!particles) {
            return;
        }
        RandomSource r = lv.random;
        // lots of particles: chips of every log, a good part of the leaves
        for (int i = 0; i < logs.size(); i++) {
            if (logs.size() > 90 && r.nextInt(2) == 0) {
                continue;
            }
            BlockPos p = logs.get(i);
            lv.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, logSt.get(i)), p.getX() + 0.5D,
                    p.getY() + 0.5D, p.getZ() + 0.5D, 14, 0.4D, 0.4D, 0.4D, 0.12D);
        }
        for (int i = 0; i < leaves.size(); i++) {
            if (r.nextInt(Math.max(1, leaves.size() / 140) + 0) != 0) {
                continue;
            }
            BlockPos p = leaves.get(i);
            lv.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leafSt.get(i)), p.getX() + 0.5D,
                    p.getY() + 0.5D, p.getZ() + 0.5D, 8, 0.6D, 0.5D, 0.6D, 0.08D);
        }
    }

    /** the whole trunk base is missing (explosion ...) */
    public static boolean baseGone(ServerLevel lv, TreeEntity e) {
        TreeTypes.Type t = e.type();
        if (t == null) {
            return false;
        }
        int by = (int) Math.floor(e.getY() + 0.5D);
        boolean any = false;
        for (var en : e.cells().entrySet()) {
            if (BlockPos.getY(en.getKey()) != by || t.isLeaf(en.getValue())) {
                continue;
            }
            BlockPos p = BlockPos.of(en.getKey());
            if (!lv.hasChunk(p.getX() >> 4, p.getZ() >> 4)) {
                return false;
            }
            any = true;
            BlockState st = t.stateOf(e.rot(), en.getValue());
            if (st != null && lv.getBlockState(p).getBlock() == st.getBlock()) {
                return false;
            }
        }
        return any;
    }

    /** the tree that owns this block, or null */
    public static TreeEntity treeAt(Level lv, BlockPos pos) {
        for (TreeEntity t : lv.getEntitiesOfClass(TreeEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(40.0D))) {
            if (t.standing() && t.isTreeActive() && t.owns(pos)) {
                return t;
            }
        }
        return null;
    }

    private static boolean mayBreak(Player p) {
        return p.isCreative() && p.hasPermissions(2);
    }

    private static void handleHit(ServerPlayer p, int id) {
        if (p == null || !(p.level().getEntity(id) instanceof TreeEntity t) || !t.standing() || !t.isTreeActive()) {
            return;
        }
        ToolStat st = toolOf(p.getMainHandItem());
        TreeTypes.Type ty = t.type();
        if (st == null || ty == null) {
            return;
        }
        if (onCooldown(p, st)) {
            return;
        }
        if (inRadiation((ServerLevel) p.level(), t.blockPosition())) {
            return;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(6.5D));
        Vec3 pos = t.position();
        if (ty.rayLogs(t.rot(), eye.subtract(pos), end.subtract(pos)) == null) {
            return;
        }
        t.chop(p, st);
    }

    public static boolean inRadiation(ServerLevel lv, BlockPos p) {
        return ZoneRegistry.get(lv.getServer()).radiationAt(lv.dimension().location().toString(), p.getX() + 0.5D,
                p.getY() + 0.5D, p.getZ() + 0.5D) != null;
    }

    /** logs and leaves of any wood (the blocks the trees are made of) */
    public static boolean isTreeBlock(BlockState s) {
        return s.is(BlockTags.LOGS) || s.getBlock() instanceof LeavesBlock;
    }

    /** the blocks of a tree cannot be mined (they are chopped with a tool); in a radiation zone no tree block can */
    @SubscribeEvent
    public static void onLeftBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (mayBreak(e.getEntity())) {
            return;
        }
        if (treeAt(e.getLevel(), e.getPos()) != null) {
            e.setCanceled(true);
            return;
        }
        if (e.getLevel() instanceof ServerLevel sl && isTreeBlock(sl.getBlockState(e.getPos()))
                && inRadiation(sl, e.getPos())) {
            e.setCanceled(true);
            return;
        }
        // an old tree is chopped with a tool, not mined (the click itself is handled in TreePick / handleBlockHit)
        if (toolOf(e.getEntity().getMainHandItem()) != null && treePart(e.getLevel().getBlockState(e.getPos()))
                && (e.getLevel().isClientSide ? looksNatural(e.getLevel(), e.getPos())
                        : e.getLevel() instanceof ServerLevel sl2 && oldCluster(sl2, e.getPos()) != null)) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBreakBlock(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof Level lv) || mayBreak(e.getPlayer())) {
            return;
        }
        if (treeAt(lv, e.getPos()) != null) {
            e.setCanceled(true);
        } else if (lv instanceof ServerLevel sl && isTreeBlock(e.getState()) && inRadiation(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------------------------------------- old trees: chopping
    /** any leaves: trees built by hand have persistent leaves */
    private static boolean naturalLeafAny(BlockState s) {
        return s.getBlock() instanceof LeavesBlock;
    }

    /** the wooden decoration around a hand-built trunk (steps, slabs, trapdoors) */
    private static boolean trunkExtra(BlockState s) {
        return s.is(BlockTags.WOODEN_STAIRS) || s.is(BlockTags.WOODEN_SLABS) || s.is(BlockTags.WOODEN_TRAPDOORS);
    }

    private static boolean treePart(BlockState s) {
        return s.is(BlockTags.LOGS) || trunkExtra(s);
    }

    private static boolean stripped(BlockState s) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath()
                .startsWith("stripped_");
    }

    /** client: does this log look like a part of a natural tree (leaves of a tree close by)? */
    public static boolean looksNatural(Level lv, BlockPos p) {
        BlockState s = lv.getBlockState(p);
        if (!treePart(s)) {
            return false;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -1; dy <= 16; dy++) {
                    m.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                    if (naturalLeafAny(lv.getBlockState(m))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** hit points of the old trees being chopped (cluster base -> hp); a restart heals them */
    private static final Map<Long, Float> OLD_HP = new HashMap<>();
    private static final Map<java.util.UUID, Long> LAST_HIT = new HashMap<>();

    private static void handleBlockHit(ServerPlayer p, BlockPos pos) {
        if (p == null) {
            return;
        }
        ServerLevel lv = p.serverLevel();
        ToolStat st = toolOf(p.getMainHandItem());
        if (st == null || !lv.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)
                || p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > 8.0D * 8.0D) {
            return;
        }
        BlockState s = lv.getBlockState(pos);
        if (!treePart(s) || onCooldown(p, st) || treeAt(lv, pos) != null) {
            return;
        }
        if (inRadiation(lv, pos)) {
            return;
        }
        long now = lv.getGameTime();
        Long last = LAST_HIT.get(p.getUUID());
        if (last != null && now - last < (st.cooldown() > 0 ? 6L : 2L)) {
            return;
        }
        LAST_HIT.put(p.getUUID(), now);
        List<BlockPos> cluster = oldCluster(lv, pos);
        if (cluster == null) {
            lv.destroyBlock(pos, true, p); // a log of a building, not of a tree
            return;
        }
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        long base = Long.MAX_VALUE;
        for (BlockPos c : cluster) {
            minY = Math.min(minY, c.getY());
            maxY = Math.max(maxY, c.getY());
        }
        for (BlockPos c : cluster) {
            if (c.getY() == minY) {
                base = Math.min(base, c.asLong());
            }
        }
        float full = 100.0F * Math.max(0.8F, Math.min(2.0F, (maxY - minY + 1) / 8.0F));
        float hp = OLD_HP.getOrDefault(base, full) - st.damage();
        startCooldown(p, st);
        lv.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), pos.getX() + 0.5D, pos.getY() + 0.5D,
                pos.getZ() + 0.5D, 10, 0.25D, 0.25D, 0.25D, 0.05D);
        lv.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, TREE_HIT.get(),
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.92F + lv.random.nextFloat() * 0.16F);
        if (hp > 0.0F) {
            OLD_HP.put(base, hp);
            CraftRecipes.give(p, net.minecraft.world.item.Items.COAL, st.yield());
            return;
        }
        OLD_HP.remove(base);
        CraftRecipes.give(p, net.minecraft.world.item.Items.COAL, st.yield() * 2);
        fellOld(lv, cluster, BlockPos.of(base));
    }

    /** the blocks of the tree (logs and the wooden steps / slabs / trapdoors on them) that contains this block, or null */
    private static List<BlockPos> oldCluster(ServerLevel lv, BlockPos start) {
        List<BlockPos> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        BlockPos seed = null;
        if (lv.getBlockState(start).is(BlockTags.LOGS)) {
            seed = start;
        } else {
            for (int dx = -1; dx <= 1 && seed == null; dx++) {
                for (int dy = -1; dy <= 1 && seed == null; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = start.offset(dx, dy, dz);
                        if (lv.hasChunk(n.getX() >> 4, n.getZ() >> 4) && lv.getBlockState(n).is(BlockTags.LOGS)) {
                            seed = n;
                            break;
                        }
                    }
                }
            }
        }
        if (seed == null) {
            return null;
        }
        q.add(seed);
        seen.add(seed.asLong());
        boolean leaf = false;
        while (!q.isEmpty()) {
            BlockPos c = q.poll();
            out.add(c);
            if (out.size() > MAX_CLUSTER) {
                return null;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = c.offset(dx, dy, dz);
                        if (!lv.hasChunk(n.getX() >> 4, n.getZ() >> 4)) {
                            continue;
                        }
                        BlockState ns = lv.getBlockState(n);
                        if (ns.is(BlockTags.LOGS)) {
                            if (seen.add(n.asLong())) {
                                q.add(n);
                            }
                        } else if (trunkExtra(ns)) {
                            if (seen.add(n.asLong())) {
                                out.add(n); // part of the tree, but the search does not go on through it
                            }
                        } else if (naturalLeafAny(ns)) {
                            leaf = true;
                        }
                    }
                }
            }
        }
        // a tree has leaves up in the crown: leaves next to the logs, or within a few blocks above the top log
        if (!leaf) {
            int top = Integer.MIN_VALUE;
            for (BlockPos c : out) {
                top = Math.max(top, c.getY());
            }
            for (BlockPos c : out) {
                if (c.getY() < top - 1) {
                    continue;
                }
                for (int dx = -3; dx <= 3 && !leaf; dx++) {
                    for (int dy = -1; dy <= 3 && !leaf; dy++) {
                        for (int dz = -3; dz <= 3; dz++) {
                            BlockPos n = c.offset(dx, dy, dz);
                            if (lv.hasChunk(n.getX() >> 4, n.getZ() >> 4) && naturalLeafAny(lv.getBlockState(n))) {
                                leaf = true;
                                break;
                            }
                        }
                    }
                }
            }
        }
        return leaf ? out : null;
    }

    /** the old tree falls apart in a cloud of particles; a new one grows back somewhere later */
    private static void fellOld(ServerLevel lv, List<BlockPos> logs, BlockPos base) {
        BlockState air = Blocks.AIR.defaultBlockState();
        // the natural leaves that hang on these logs (through up to 5 leaf blocks)
        Set<Long> leaves = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Map<Long, Integer> depth = new HashMap<>();
        for (BlockPos l : logs) {
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos n = l.relative(d);
                if (lv.hasChunk(n.getX() >> 4, n.getZ() >> 4) && naturalLeafAny(lv.getBlockState(n))
                        && leaves.add(n.asLong())) {
                    depth.put(n.asLong(), 1);
                    q.add(n);
                }
            }
        }
        while (!q.isEmpty()) {
            BlockPos c = q.poll();
            int dp = depth.get(c.asLong());
            if (dp >= 5) {
                continue;
            }
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos n = c.relative(d);
                if (lv.hasChunk(n.getX() >> 4, n.getZ() >> 4) && naturalLeafAny(lv.getBlockState(n))
                        && leaves.add(n.asLong())) {
                    depth.put(n.asLong(), dp + 1);
                    q.add(n);
                }
            }
        }
        RandomSource r = lv.random;
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(lv.getBlockState(base).getBlock())
                .getPath();
        String species = path.contains("birch") ? "birch" : (path.contains("spruce") ? "spruce" : "oak");
        int step = Math.max(1, logs.size() / 70);
        int i = 0;
        for (BlockPos p : logs) {
            BlockState cur = lv.getBlockState(p);
            lv.setBlock(p, air, 2 | 16);
            if (i++ % step == 0) {
                lv.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, cur), p.getX() + 0.5D, p.getY() + 0.5D,
                        p.getZ() + 0.5D, 14, 0.4D, 0.4D, 0.4D, 0.12D);
            }
        }
        int lstep = Math.max(1, leaves.size() / 140);
        i = 0;
        for (long k : leaves) {
            BlockPos p = BlockPos.of(k);
            BlockState cur = lv.getBlockState(p);
            lv.setBlock(p, air, 2 | 16);
            if (i++ % lstep == 0) {
                lv.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, cur), p.getX() + 0.5D, p.getY() + 0.5D,
                        p.getZ() + 0.5D, 8, 0.6D, 0.5D, 0.6D, 0.08D);
            }
        }
        lv.playSound(null, base.getX() + 0.5D, base.getY() + 1.5D, base.getZ() + 0.5D, TREE_FALL.get(),
                net.minecraft.sounds.SoundSource.BLOCKS, 4.0F, 1.0F);
        int v = TreeTypes.pick(species, r);
        if (v >= 0) {
            addPending(lv, base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, v, r.nextInt(100));
        }
    }

    /** a felled tree grows back later */
    static void addPending(TreeEntity e) {
        if (e.level() instanceof ServerLevel sl) {
            addPending(sl, e.getX(), e.getY(), e.getZ(), e.variant(), e.slot());
        }
    }

    static void addPending(ServerLevel sl, double x, double y, double z, int variant, int slot) {
        TreeData d = TreeData.get(sl.getServer());
        if (d.respawnMinutes <= 0) {
            return;
        }
        d.pending.add(new TreeData.Pending(sl.dimension().location().toString(), x, y, z, variant, slot,
                sl.getGameTime() + d.respawnMinutes * 1200L));
        d.setDirty();
    }

    /** a random place for the tree: grass only, outside of the radiation zones, not in front of the players */
    private static BlockPos findSpot(ServerLevel lv, TreeData.Pending p, int rot) {
        TreeTypes.Type ty = TreeTypes.get(p.variant());
        if (ty == null) {
            return null;
        }
        RandomSource r = lv.random;
        var zones = ZoneRegistry.get(lv.getServer()).all();
        String dim = lv.dimension().location().toString();
        for (int tries = 0; tries < 40; tries++) {
            double ang = r.nextDouble() * Math.PI * 2.0D;
            double dist = 16.0D + r.nextDouble() * 120.0D;
            int x = (int) Math.floor(p.x() + Math.cos(ang) * dist);
            int z = (int) Math.floor(p.z() + Math.sin(ang) * dist);
            if (!lv.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            int y = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (!lv.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) || !freeFor(lv.getBlockState(pos))) {
                continue;
            }
            boolean close = false;
            for (ServerPlayer pl : lv.players()) {
                double dx = pl.getX() - x;
                double dz = pl.getZ() - z;
                if (dx * dx + dz * dz < 24.0D * 24.0D) {
                    close = true;
                    break;
                }
            }
            if (close) {
                continue;
            }
            double fx = ty.alignX(rot);
            double fz = ty.alignZ(rot);
            double px = Math.round(x - fx) + fx;
            double pz = Math.round(z - fz) + fz;
            double reach = ty.reach();
            net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(px - reach, y - 1, pz - reach,
                    px + reach, y + reach, pz + reach);
            boolean rad = false;
            for (ZoneRegistry.Zone zn : zones) {
                if (zn.type.equals(ZoneRegistry.RADIATION) && zn.dim.equals(dim) && zn.overlaps(area)) {
                    rad = true;
                    break;
                }
            }
            if (rad) {
                continue;
            }
            if (!lv.getEntitiesOfClass(TreeEntity.class, new net.minecraft.world.phys.AABB(px - 4, y - 2, pz - 4,
                    px + 4, y + 6, pz + 4)).isEmpty()) {
                continue;
            }
            // the model must fit: only free space (air, plants, leaves) and grass under every base block
            TreeEntity probe = new TreeEntity(TREE.get(), lv);
            probe.setPos(px, y, pz);
            probe.init(p.variant(), rot, p.slot());
            boolean ok = true;
            BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
            for (var en : probe.cells().entrySet()) {
                mp.set(en.getKey());
                if (!lv.hasChunk(mp.getX() >> 4, mp.getZ() >> 4)) {
                    ok = false;
                    break;
                }
                if (!freeFor(lv.getBlockState(mp))) {
                    ok = false;
                    break;
                }
                if (mp.getY() == y && !ty.isLeaf(en.getValue())
                        && !lv.getBlockState(mp.below()).is(Blocks.GRASS_BLOCK)) {
                    ok = false;
                    break;
                }
            }
            probe.discard();
            if (ok) {
                return pos;
            }
        }
        return null;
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
            if (lv.players().isEmpty() || !lv.hasChunk(BlockPos.containing(p.x(), p.y(), p.z()).getX() >> 4,
                    BlockPos.containing(p.x(), p.y(), p.z()).getZ() >> 4)) {
                continue; // wait until somebody is around
            }
            int rot = lv.random.nextInt(4);
            BlockPos spot = findSpot(lv, p, rot);
            if (spot == null) {
                continue; // no good place right now, try again later
            }
            if (plant(lv, spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, p.variant(), rot, p.slot()) != null) {
                done.add(p);
            }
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
                    if (en instanceof TreeEntity te) {
                        removeTree(lv, te, false);
                    }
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
