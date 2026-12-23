package com.rustinv;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The Rust junk piles. A pile is a WorldEdit schematic (musorka1 / musorka2) pasted into the world as real blocks by the
 * command /rustjunk place. 2-3 barrels (white or blue) stand on random rooted dirt blocks of it. The barrels are broken
 * with axes and pickaxes (a rare ordinary crate of the mod may stand on a pile too). When the last one is broken, the pile disappears 30 seconds later (the terrain under it is
 * given back, with particles) and appears again, with new barrels, 10 minutes after that.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class JunkSystem {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister
            .create(ForgeRegistries.ENTITY_TYPES, RustInventoryMod.MODID);

    /** the hit box is 1 x 1 block: the model is 1.19 x 0.76 wide and is turned by quarter turns */
    public static final RegistryObject<EntityType<JunkBarrelEntity>> BARREL = ENTITIES.register("junk_barrel",
            () -> EntityType.Builder.<JunkBarrelEntity>of(JunkBarrelEntity::new, MobCategory.MISC).sized(1.0F, 1.0F)
                    .fireImmune().clientTrackingRange(8).updateInterval(20).setShouldReceiveVelocityUpdates(false)
                    .build("rustinventory:junk_barrel"));

    // ---------------------------------------------------------------------------------------------- balance
    /** how many schematics there are (musorka1 ... musorka3) */
    public static final int VARIANTS = 3;
    /** the chance (%) that a pile gets an ordinary crate of the mod (loot_crate), on one more free spot, every time it appears */
    public static final double CRATE_CHANCE = 7.0D;
    public static final int BARRELS_MIN = 2;
    public static final int BARRELS_MAX = 3;
    /** the empty pile disappears 30 s after the last barrel */
    public static final int VANISH_TICKS = 30 * 20;
    /** and appears again 10 min later */
    public static final int RESPAWN_TICKS = 10 * 60 * 20;

    /**
     * Exactly one of these falls out of a barrel, and the chance of an item is the chance that it is the one: the
     * numbers are weights (they do not have to add up to 100). The scrap is always there.
     */
    private record Drop(String id, double chance, int count) {
    }

    private static final String SCRAP = "jeg:scrap";
    private static final int SCRAP_COUNT = 2;
    private static final List<Drop> LOOT = List.of(
            new Drop("rustinventory:sewing_kit", 8.67D, 1),
            // metal fragments are iron ingots in this mod (see RecyclerRecipes)
            new Drop("minecraft:iron_ingot", 4.33D, 1),
            new Drop("rustinventory:semi_auto_body", 1.67D, 1),
            new Drop("rustinventory:road_signs", 1.67D, 1),
            new Drop("rustinventory:sheet_metal", 1.67D, 1),
            new Drop("rustinventory:metal_spring", 1.33D, 1),
            new Drop("rustinventory:gears", 0.67D, 1),
            new Drop("rustinventory:metal_pipe", 0.67D, 1),
            new Drop("rustinventory:rope", 17.67D, 1),
            new Drop("rustinventory:metal_blade", 15.67D, 1));

    private static int serverTicks;

    private JunkSystem() {
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
    }

    // ---------------------------------------------------------------------------------------------- tools
    /**
     * The damage of one hit with this tool. Only axes and pickaxes break barrels: stone ones in 3 hits, iron and
     * better in 2 (a 50 hit points barrel: 17 x 3 = 51, 25 x 2 = 50); wooden and golden ones in 4.
     */
    static int damageOf(ItemStack stack) {
        if (!(stack.getItem() instanceof DiggerItem tool) || !(tool instanceof AxeItem || tool instanceof PickaxeItem)) {
            return 0;
        }
        int level = tool.getTier().getLevel();
        int hits = level >= 2 ? 2 : (level == 1 ? 3 : 4);
        return (int) Math.ceil((double) JunkBarrelEntity.MAX_HP / hits);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        if (!(e.getTarget() instanceof JunkBarrelEntity barrel) || e.getEntity().level().isClientSide) {
            return;
        }
        e.setCanceled(true);
        Player p = e.getEntity();
        int damage = damageOf(p.getMainHandItem());
        // a swing is counted only when the tool has recharged, as in the old Minecraft
        if (damage <= 0 || p.getAttackStrengthScale(0.5F) < 0.9F) {
            return;
        }
        p.resetAttackStrengthTicker();
        barrel.hit(p, damage);
    }

    // ---------------------------------------------------------------------------------------------- loot
    static void dropLoot(ServerLevel level, double x, double y, double z) {
        RandomSource r = level.getRandom();
        List<ItemStack> out = new ArrayList<>();
        add(out, SCRAP, SCRAP_COUNT);
        double total = 0.0D;
        for (Drop d : LOOT) {
            total += d.chance();
        }
        double roll = r.nextDouble() * total;
        Drop pick = LOOT.get(LOOT.size() - 1);
        for (Drop d : LOOT) {
            roll -= d.chance();
            if (roll < 0.0D) {
                pick = d;
                break;
            }
        }
        add(out, pick.id(), pick.count());
        for (ItemStack s : out) {
            ItemEntity ie = new ItemEntity(level, x, y, z, s);
            ie.setDeltaMovement((r.nextDouble() - 0.5D) * 0.2D, 0.2D, (r.nextDouble() - 0.5D) * 0.2D);
            ie.setDefaultPickUpDelay();
            level.addFreshEntity(ie);
        }
    }

    private static void add(List<ItemStack> out, String id, int count) {
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        if (it != null && it != Items.AIR) {
            out.add(new ItemStack(it, count));
        }
    }

    // ---------------------------------------------------------------------------------------------- piles
    /** a barrel has been broken: when it was the last one, the pile starts to vanish */
    static void barrelBroken(MinecraftServer server, int pileId) {
        JunkData d = JunkData.get(server);
        for (JunkData.Pile p : d.piles) {
            if (p.id == pileId) {
                p.remaining = Math.max(0, p.remaining - 1);
                if (p.remaining == 0 && p.state == JunkData.ACTIVE) {
                    p.state = JunkData.EMPTY;
                    p.at = server.overworld().getGameTime() + VANISH_TICKS;
                }
                d.setDirty();
                return;
            }
        }
    }

    private static ServerLevel levelOf(MinecraftServer server, String dim) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dim)));
    }

    /** every chunk the pile can touch is loaded: nothing is done to a pile somebody cannot see */
    private static boolean loaded(ServerLevel level, JunkData.Pile p, int radius) {
        BlockPos a = p.anchor;
        return level.hasChunkAt(a) && level.hasChunkAt(a.offset(radius, 0, radius))
                && level.hasChunkAt(a.offset(-radius, 0, radius)) && level.hasChunkAt(a.offset(radius, 0, -radius))
                && level.hasChunkAt(a.offset(-radius, 0, -radius));
    }

    /** puts the blocks of the pile into the world (remembering what was there) and the barrels on it */
    private static boolean paste(ServerLevel level, JunkData.Pile pile) {
        JunkSchem s = JunkSchem.get(level.getServer(), pile.variant);
        if (s == null) {
            return false;
        }
        pile.origPos.clear();
        pile.origState.clear();
        for (int y = 0; y < s.h; y++) {
            for (int z = 0; z < s.l; z++) {
                for (int x = 0; x < s.w; x++) {
                    BlockState st = s.at(x, y, z);
                    if (st == null) {
                        continue;
                    }
                    BlockPos p = s.pos(pile.anchor, pile.rot, x, y, z);
                    pile.origPos.add(p);
                    pile.origState.add(level.getBlockState(p));
                    level.setBlock(p, JunkSchem.turn(st, pile.rot), 2 | 16);
                }
            }
        }
        spawnBarrels(level, pile, s);
        pile.state = JunkData.ACTIVE;
        return true;
    }

    private static void spawnBarrels(ServerLevel level, JunkData.Pile pile, JunkSchem s) {
        RandomSource r = level.getRandom();
        List<int[]> spots = new ArrayList<>(s.spots);
        Collections.shuffle(spots, new java.util.Random(r.nextLong()));
        int want = BARRELS_MIN + r.nextInt(BARRELS_MAX - BARRELS_MIN + 1);
        List<int[]> chosen = new ArrayList<>();
        // barrels are kept 2 blocks apart when there is room for it, 1 block otherwise
        for (int gap = 2; gap >= 1 && chosen.size() < want; gap--) {
            for (int[] spot : spots) {
                if (chosen.size() >= want) {
                    break;
                }
                if (chosen.contains(spot)) {
                    continue;
                }
                boolean ok = true;
                for (int[] c : chosen) {
                    if (Math.max(Math.abs(c[0] - spot[0]), Math.abs(c[2] - spot[2])) < gap) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    chosen.add(spot);
                }
            }
        }
        // a rare crate of the mod on one more free spot (a block: it is given back with the rest of the pile)
        if (r.nextDouble() * 100.0D < CRATE_CHANCE) {
            for (int[] spot : spots) {
                if (chosen.contains(spot)) {
                    continue;
                }
                BlockPos cp = s.pos(pile.anchor, pile.rot, spot[0], spot[1] + 1, spot[2]);
                pile.origPos.add(cp);
                pile.origState.add(level.getBlockState(cp));
                level.setBlock(cp, BoatRegistry.CRATE.get().defaultBlockState(), 3);
                break;
            }
        }
        pile.remaining = 0;
        for (int[] spot : chosen) {
            BlockPos p = s.pos(pile.anchor, pile.rot, spot[0], spot[1] + 1, spot[2]);
            JunkBarrelEntity b = BARREL.get().create(level);
            if (b == null) {
                continue;
            }
            b.moveTo(p.getX() + 0.5D, p.getY(), p.getZ() + 0.5D, 0.0F, 0.0F);
            b.setup(r.nextInt(2), r.nextInt(4), pile.id);
            level.addFreshEntity(b);
            pile.remaining++;
        }
        if (pile.remaining == 0) {
            pile.state = JunkData.EMPTY;
            pile.at = level.getServer().overworld().getGameTime() + VANISH_TICKS;
        }
    }

    /** the pile appears again at once: its barrels are taken away, the terrain given back, a new pile put */
    private static void forceRespawn(ServerLevel level, JunkData.Pile p, int radius) {
        removeBarrels(level, p, radius);
        if (p.state != JunkData.GONE) {
            vanish(level, p, false);
        }
        paste(level, p);
    }

    /** takes the pile away and gives the terrain back (what the players have built on it stays) */
    private static void vanish(ServerLevel level, JunkData.Pile pile, boolean effects) {
        JunkSchem s = JunkSchem.get(level.getServer(), pile.variant);
        Map<BlockPos, BlockState> placed = new HashMap<>();
        if (s != null) {
            for (int y = 0; y < s.h; y++) {
                for (int z = 0; z < s.l; z++) {
                    for (int x = 0; x < s.w; x++) {
                        BlockState st = s.at(x, y, z);
                        if (st != null) {
                            placed.put(s.pos(pile.anchor, pile.rot, x, y, z), JunkSchem.turn(st, pile.rot));
                        }
                    }
                }
            }
        }
        for (int k = 0; k < pile.origPos.size(); k++) {
            BlockPos p = pile.origPos.get(k);
            BlockState was = placed.get(p);
            if (was == null || level.getBlockState(p) == was) {
                level.setBlock(p, pile.origState.get(k), 2 | 16);
            }
        }
        pile.origPos.clear();
        pile.origState.clear();
        if (effects) {
            double cx = pile.anchor.getX() + 0.5D;
            double cy = pile.anchor.getY() + 1.0D;
            double cz = pile.anchor.getZ() + 0.5D;
            double r = (s != null ? s.radius() : 4) * 0.5D;
            level.sendParticles(ParticleTypes.CLOUD, cx, cy, cz, 80, r, 0.8D, r, 0.03D);
            level.sendParticles(ParticleTypes.POOF, cx, cy, cz, 40, r, 0.6D, r, 0.02D);
            level.playSound(null, cx, cy, cz, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1.5F, 0.7F);
        }
    }

    private static void removeBarrels(ServerLevel level, JunkData.Pile pile, int radius) {
        AABB box = new AABB(pile.anchor).inflate(radius, 14.0D, radius);
        for (JunkBarrelEntity b : level.getEntitiesOfClass(JunkBarrelEntity.class, box)) {
            if (b.pileId() == pile.id) {
                b.discard();
            }
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++serverTicks % 20 != 0) {
            return;
        }
        MinecraftServer server = e.getServer();
        JunkData d = JunkData.get(server);
        if (d.piles.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        for (JunkData.Pile p : new ArrayList<>(d.piles)) {
            if (!p.instant && (p.state == JunkData.ACTIVE || now < p.at)) {
                continue;
            }
            ServerLevel level = levelOf(server, p.dim);
            JunkSchem s = JunkSchem.get(server, p.variant);
            int radius = s != null ? s.radius() : 8;
            if (level == null || !loaded(level, p, radius)) {
                continue;
            }
            if (p.instant) {
                forceRespawn(level, p, radius);
                p.instant = false;
                d.setDirty();
                continue;
            }
            if (p.state == JunkData.EMPTY) {
                vanish(level, p, true);
                p.state = JunkData.GONE;
                p.at = now + RESPAWN_TICKS;
                d.setDirty();
            } else if (p.state == JunkData.GONE) {
                // not on somebody who stands there
                AABB box = new AABB(p.anchor).inflate(radius, 12.0D, radius);
                if (!level.getEntitiesOfClass(Player.class, box).isEmpty()) {
                    p.at = now + 100;
                } else if (paste(level, p)) {
                    d.setDirty();
                } else {
                    p.at = now + 1200;
                }
                d.setDirty();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- commands
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        var root = Commands.literal("rustjunk").requires(s -> s.hasPermission(2));
        root.then(Commands.literal("place")
                .then(Commands.argument("variant", IntegerArgumentType.integer(0, VARIANTS))
                        .executes(c -> place(c.getSource(), IntegerArgumentType.getInteger(c, "variant"), -1))
                        .then(Commands.argument("rotation", IntegerArgumentType.integer(0, 3))
                                .executes(c -> place(c.getSource(), IntegerArgumentType.getInteger(c, "variant"),
                                        IntegerArgumentType.getInteger(c, "rotation"))))));
        root.then(Commands.literal("remove").executes(c -> remove(c.getSource())));
        root.then(Commands.literal("respawn").executes(c -> respawnAll(c.getSource())));
        root.then(Commands.literal("list").executes(c -> list(c.getSource())));
        e.getDispatcher().register(root);
    }

    /** /rustjunk place <1|2|3|0 = any> [rotation 0-3]: the pile is put around the moderator, turned as he looks */
    private static int place(CommandSourceStack src, int variant, int rotArg) throws CommandSyntaxException {
        ServerPlayer pl = src.getPlayerOrException();
        ServerLevel level = src.getLevel();
        JunkData d = JunkData.get(src.getServer());
        String dim = level.dimension().location().toString();
        BlockPos anchor = BlockPos.containing(pl.position());
        for (JunkData.Pile o : d.piles) {
            if (o.dim.equals(dim) && Math.abs(o.anchor.getX() - anchor.getX()) < 6
                    && Math.abs(o.anchor.getZ() - anchor.getZ()) < 6) {
                src.sendFailure(Component.literal("Рядом уже есть мусорка #" + o.id));
                return 0;
            }
        }
        JunkData.Pile p = new JunkData.Pile();
        p.id = d.nextId++;
        p.dim = dim;
        p.anchor = anchor;
        p.variant = variant == 0 ? 1 + level.getRandom().nextInt(VARIANTS) : variant;
        p.rot = rotArg >= 0 ? rotArg : (Mth.floor(pl.getYRot() / 90.0F + 0.5F) & 3);
        if (!paste(level, p)) {
            src.sendFailure(Component.literal("Не удалось прочитать схематику musorka" + p.variant));
            return 0;
        }
        d.piles.add(p);
        d.setDirty();
        src.sendSuccess(() -> Component.literal("Мусорка #" + p.id + " (вид " + p.variant + ") поставлена, бочек: "
                + p.remaining), true);
        return 1;
    }

    private static JunkData.Pile nearest(CommandSourceStack src, JunkData d) {
        String dim = src.getLevel().dimension().location().toString();
        JunkData.Pile best = null;
        double bd = 24.0D * 24.0D;
        for (JunkData.Pile p : d.piles) {
            if (!p.dim.equals(dim)) {
                continue;
            }
            double dist = p.anchor.distToCenterSqr(src.getPosition());
            if (dist < bd) {
                bd = dist;
                best = p;
            }
        }
        return best;
    }

    /** /rustjunk remove: takes away the nearest pile (within 24 blocks) for good */
    private static int remove(CommandSourceStack src) {
        JunkData d = JunkData.get(src.getServer());
        JunkData.Pile p = nearest(src, d);
        if (p == null) {
            src.sendFailure(Component.literal("В радиусе 24 блоков мусорок нет"));
            return 0;
        }
        ServerLevel level = levelOf(src.getServer(), p.dim);
        if (level != null) {
            JunkSchem s = JunkSchem.get(src.getServer(), p.variant);
            removeBarrels(level, p, s != null ? s.radius() : 8);
            vanish(level, p, false);
        }
        d.piles.remove(p);
        d.setDirty();
        src.sendSuccess(() -> Component.literal("Мусорка #" + p.id + " удалена"), true);
        return 1;
    }

    /** /rustjunk respawn: every pile appears again at once, with new barrels (the unloaded ones when they are loaded) */
    private static int respawnAll(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        JunkData d = JunkData.get(server);
        if (d.piles.isEmpty()) {
            src.sendSuccess(() -> Component.literal("Мусорок нет"), false);
            return 0;
        }
        int done = 0;
        int waiting = 0;
        for (JunkData.Pile p : d.piles) {
            ServerLevel level = levelOf(server, p.dim);
            JunkSchem s = JunkSchem.get(server, p.variant);
            int radius = s != null ? s.radius() : 8;
            if (level != null && loaded(level, p, radius)) {
                forceRespawn(level, p, radius);
                p.instant = false;
                done++;
            } else {
                p.instant = true;
                waiting++;
            }
        }
        d.setDirty();
        int doneNow = done;
        int waitingNow = waiting;
        src.sendSuccess(() -> Component.literal("Мусорки перезапущены: " + doneNow + ", ждут загрузки чанков: "
                + waitingNow), true);
        return done + waiting;
    }

    private static int list(CommandSourceStack src) {
        JunkData d = JunkData.get(src.getServer());
        if (d.piles.isEmpty()) {
            src.sendSuccess(() -> Component.literal("Мусорок нет"), false);
            return 0;
        }
        long now = src.getServer().overworld().getGameTime();
        for (JunkData.Pile p : d.piles) {
            String st;
            if (p.state == JunkData.ACTIVE) {
                st = "бочек: " + p.remaining;
            } else if (p.state == JunkData.EMPTY) {
                st = "пустая, исчезнет через " + Math.max(0, (p.at - now) / 20) + " с";
            } else {
                st = "исчезла, вернётся через " + Math.max(0, (p.at - now) / 20) + " с";
            }
            String line = "#" + p.id + " вид " + p.variant + " " + p.dim + " (" + p.anchor.getX() + ", "
                    + p.anchor.getY() + ", " + p.anchor.getZ() + ") - " + st;
            src.sendSuccess(() -> Component.literal(line), false);
        }
        return d.piles.size();
    }
}
