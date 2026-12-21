package com.rustinv;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Building: the Building Plan (aim, pick a piece on the wheel, left click places it) and the Hammer / Mallet
 * (wheel: rotate / upgrade / demolish, left click applies the mode to the piece you aim at).
 * Pieces are entities with a solid box, not blocks: placing one never replaces or breaks a block (grass stays).
 * C4 (jeg:explosive_charge) sticks to pieces with left click, see C4Entity; raid damage is in BuildRaid / RaidEvents.
 *
 * Hook-up: one line in the mod constructor: BuildSystem.register(modBus);
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BuildSystem {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RustInventoryMod.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RustInventoryMod.MODID);

    public static final RegistryObject<Item> HAMMER = ITEMS.register("hammer",
            () -> new NamedItem(new Item.Properties().stacksTo(1), "item.rustinventory.hammer", "Киянка"));
    public static final RegistryObject<Item> PLAN = ITEMS.register("building_plan",
            () -> new NamedItem(new Item.Properties().stacksTo(1), "item.rustinventory.building_plan", "План постройки"));
    public static final RegistryObject<Item> METAL_DOOR = ITEMS.register("metal_door",
            () -> new NamedItem(new Item.Properties().stacksTo(8), "item.rustinventory.metal_door", "Металлическая дверь"));
    public static final RegistryObject<Item> WOODEN_DOOR = ITEMS.register("wooden_door",
            () -> new NamedItem(new Item.Properties().stacksTo(8), "item.rustinventory.wooden_door", "Деревянная дверь"));
    public static final RegistryObject<Item> MVK_DOOR = ITEMS.register("mvk_door",
            () -> new NamedItem(new Item.Properties().stacksTo(4), "item.rustinventory.mvk_door", "Дверь МВК"));
    public static final RegistryObject<Item> CODE_LOCK = ITEMS.register("code_lock",
            () -> new NamedItem(new Item.Properties().stacksTo(16), "item.rustinventory.code_lock", "Кодовый замок"));
    public static final RegistryObject<Item> CHEST_ITEM = ITEMS.register("chest",
            () -> new NamedItem(new Item.Properties().stacksTo(4), "item.rustinventory.chest", "Большой деревянный сундук"));
    public static final RegistryObject<Item> LADDER_ITEM = ITEMS.register("ladder",
            () -> new NamedItem(new Item.Properties().stacksTo(8), "item.rustinventory.ladder", "Настенная лестница"));
    public static final RegistryObject<Item> FURNACE_ITEM = ITEMS.register("furnace",
            () -> new NamedItem(new Item.Properties().stacksTo(4), "item.rustinventory.furnace", "Печь"));
    public static final RegistryObject<Item> BAG_ITEM = ITEMS.register("sleeping_bag",
            () -> new NamedItem(new Item.Properties().stacksTo(5), "item.rustinventory.sleeping_bag", "Спальный мешок"));
    public static final RegistryObject<Item> BEAN_GRENADE = ITEMS.register("bean_grenade",
            () -> new NamedItem(new Item.Properties().stacksTo(8), "item.rustinventory.bean_grenade", "Бобовая граната"));
    public static final RegistryObject<Item> BEAN_SATCHEL = ITEMS.register("bean_satchel",
            () -> new NamedItem(new Item.Properties().stacksTo(4), "item.rustinventory.bean_satchel",
                    "Связка бобовых гранат"));
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister
            .create(ForgeRegistries.MENU_TYPES, RustInventoryMod.MODID);
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<FurnaceMenu>> FURNACE_MENU = MENUS
            .register("furnace", () -> net.minecraftforge.common.extensions.IForgeMenuType.create(FurnaceMenu::new));
    public static final String FURNACE_TITLE_KEY = "gui.rustinventory.furnace";
    public static final RegistryObject<EntityType<BuildPieceEntity>> PIECE = ENTITIES.register("build_piece",
            () -> EntityType.Builder.<BuildPieceEntity>of(BuildPieceEntity::new, MobCategory.MISC).sized(0.5F, 0.5F)
                    .clientTrackingRange(10).updateInterval(20).setShouldReceiveVelocityUpdates(false).fireImmune()
                    .build("rustinventory:build_piece"));
    public static final RegistryObject<EntityType<LootBagEntity>> LOOT_BAG = ENTITIES.register("loot_bag",
            () -> EntityType.Builder.<LootBagEntity>of(LootBagEntity::new, MobCategory.MISC).sized(0.55F, 0.5F)
                    .clientTrackingRange(8).updateInterval(5).setShouldReceiveVelocityUpdates(true).fireImmune()
                    .build("rustinventory:loot_bag"));
    public static final RegistryObject<EntityType<C4Entity>> C4 = ENTITIES.register("placed_c4",
            () -> EntityType.Builder.<C4Entity>of(C4Entity::new, MobCategory.MISC).sized(0.4F, 0.4F)
                    .clientTrackingRange(8).updateInterval(20).setShouldReceiveVelocityUpdates(false).fireImmune()
                    .build("rustinventory:placed_c4"));

    /** hammer modes */
    public static final int ROTATE = 0;
    public static final int UPGRADE = 1;
    public static final int DEMOLISH = 2;
    /** upgrade straight to this tier (the cost is that tier's price, not the sum of the steps) */
    public static final int UPGRADE_STONE = 3;
    public static final int UPGRADE_METAL = 4;
    public static final int UPGRADE_WOOD = 5;
    public static final double HAMMER_REACH = 5.0D;
    public static final double C4_REACH = 5.0D;

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "build"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** op 0: place the selected piece, 1: select piece val, 2: hammer mode val, 3: hammer click, 4: stick C4 */
    public record Msg(int op, int val) {
    }

    static {
        CH.registerMessage(0, Msg.class, (m, b) -> {
            b.writeVarInt(m.op());
            b.writeVarInt(m.val());
        }, b -> new Msg(b.readVarInt(), b.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) {
                    handle(p, m);
                }
            });
            ctx.get().setPacketHandled(true);
        });
    }

    /** client to server: a code typed on the keypad. mode 0: set the master code of a new lock, 1: try a code */
    public record CodeMsg(int entityId, int mode, String code) {
    }

    /** server to client: open the keypad for the door. mode 0: master code, 1: enter code */
    public record OpenMsg(int entityId, int mode) {
    }

    static {
        CH.registerMessage(1, CodeMsg.class, (m, b) -> {
            b.writeVarInt(m.entityId());
            b.writeVarInt(m.mode());
            b.writeUtf(m.code(), 8);
        }, b -> new CodeMsg(b.readVarInt(), b.readVarInt(), b.readUtf(8)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) {
                    code(p, m);
                }
            });
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(2, OpenMsg.class, (m, b) -> {
            b.writeVarInt(m.entityId());
            b.writeVarInt(m.mode());
        }, b -> new OpenMsg(b.readVarInt(), b.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                    net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> BuildClient.openCode(m.entityId(), m.mode())));
            ctx.get().setPacketHandled(true);
        });
    }

    private BuildSystem() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        BuildSounds.SOUNDS.register(modBus);
        modBus.addListener(BuildSystem::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(HAMMER);
            e.accept(BEAN_GRENADE);
            e.accept(BEAN_SATCHEL);
            e.accept(PLAN);
            e.accept(METAL_DOOR);
            e.accept(WOODEN_DOOR);
            e.accept(MVK_DOOR);
            e.accept(CODE_LOCK);
            e.accept(CHEST_ITEM);
            e.accept(LADDER_ITEM);
            e.accept(FURNACE_ITEM);
            e.accept(BAG_ITEM);
        }
    }

    /** an item with a name that works even without a language entry */
    public static final class NamedItem extends Item {
        private final String key;
        private final String fallback;

        public NamedItem(Properties p, String key, String fallback) {
            super(p);
            this.key = key;
            this.fallback = fallback;
        }

        @Override
        public Component getName(ItemStack stack) {
            return Component.translatableWithFallback(this.key, this.fallback);
        }
    }

    /** 0 = C4, 1 = bean grenade, 2 = bean grenade satchel, -1 = not a stick-on charge */
    public static int chargeKind(ItemStack s) {
        if (isC4(s)) {
            return 0;
        }
        if (s.is(BEAN_GRENADE.get())) {
            return 1;
        }
        return s.is(BEAN_SATCHEL.get()) ? 2 : -1;
    }

    public static boolean isCharge(ItemStack s) {
        return chargeKind(s) >= 0;
    }

    public static boolean isC4(ItemStack s) {
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(s.getItem());
        return k != null && k.getNamespace().equals("jeg") && k.getPath().equals("explosive_charge");
    }

    // ------------------------------------------------------------------------------------------ upgrade costs

    /**
     * what upgrading a piece to this tier costs: wood = wood (minecraft:coal), stone = cobblestone, metal = iron ingots
     * ("metal fragments"). Wood is only got by upgrading straw: new pieces are placed as straw.
     */
    public static Item upgradeItem(int tier) {
        return tier == 0 ? Items.COAL : (tier == 1 ? Items.COBBLESTONE : Items.IRON_INGOT);
    }

    public static int upgradeCost(BuildPiece piece, int tier) {
        return tier == 0 ? piece.cost : (tier == 1 ? piece.cost * 3 : piece.cost * 2);
    }

    public static int count(Player p, Item item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static void take(Player p, Item item, int n) {
        for (ItemStack s : p.getInventory().items) {
            if (n <= 0) {
                return;
            }
            if (s.is(item)) {
                int t = Math.min(n, s.getCount());
                s.shrink(t);
                n -= t;
            }
        }
    }

    // ------------------------------------------------------------------------------------------ server

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    private static void handle(ServerPlayer p, Msg m) {
        ItemStack hand = p.getMainHandItem();
        switch (m.op()) {
            case 0 -> {
                if (hand.is(PLAN.get())) {
                    place(p, hand);
                }
            }
            case 1 -> {
                if (hand.is(PLAN.get())) {
                    hand.getOrCreateTag().putInt("Piece", Math.floorMod(m.val(), BuildPiece.values().length));
                }
            }
            case 2 -> {
                if (hand.is(HAMMER.get())) {
                    hand.getOrCreateTag().putInt("Mode", Math.floorMod(m.val(), 6));
                }
            }
            case 3 -> {
                if (hand.is(HAMMER.get())) {
                    hammer(p, hand);
                }
            }
            case 4 -> {
                if (isCharge(hand)) {
                    stickC4(p, hand);
                }
            }
            case 5 -> placeDoor(p, hand);
            case 6 -> toggleDoor(p);
            case 7 -> lockRequest(p, hand);
            case 8 -> keypadRequest(p);
            case 9 -> placeChest(p, hand);
            case 10 -> placeLadder(p, hand);
            case 11 -> placeFurnace(p, hand);
            case 12 -> placeBag(p, hand);
            default -> {
            }
        }
    }

    private static void place(ServerPlayer p, ItemStack plan) {
        Level level = p.level();
        BuildPiece piece = BuildLogic.selected(plan);
        BuildLogic.Target t = BuildLogic.compute(level, p, piece);
        if (t == null || !t.fits || !BuildLogic.affordable(p, piece)) {
            return;
        }
        BuildLogic.pay(p, piece);
        // every new piece of the plan is straw (-1): wood is got by upgrading it
        BuildLogic.spawn(level, piece, t.cx, t.y, t.cz, t.rot, p.getUUID(), -1, -1.0F);
        level.playSound(null, t.cx, t.y, t.cz, TreeSystem.BUILD_PLACE.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static BuildPieceEntity masterOf(List<BuildPieceEntity> group, BuildPieceEntity fallback) {
        for (BuildPieceEntity g : group) {
            if (g.isMaster()) {
                return g;
            }
        }
        return fallback;
    }

    private static void hammer(ServerPlayer p, ItemStack hammer) {
        Level level = p.level();
        BuildLogic.Hit h = BuildLogic.raycast(level, p, HAMMER_REACH);
        if (h == null || h.ent == null) {
            return;
        }
        BuildPieceEntity piece = h.ent;
        UUID owner = piece.owner();
        boolean mine = owner == null || owner.equals(p.getUUID()) || p.getAbilities().instabuild
                || p.hasPermissions(2);
        if (!mine) {
            say(p, "Эта постройка чужая.");
            return;
        }
        List<BuildPieceEntity> group = BuildLogic.groupOf(level, piece);
        BuildPieceEntity m = masterOf(group, piece);
        BuildPiece kind = m.kind();
        double ax = m.anchorX();
        double ay = m.anchorY();
        double az = m.anchorZ();
        int tier = m.tier();
        float hp = m.hp();
        int mode = hammer.hasTag() ? hammer.getTag().getInt("Mode") : ROTATE;
        Vec3 c = m.getBoundingBox().getCenter();
        if ((kind == BuildPiece.CHEST || kind == BuildPiece.LADDER || kind == BuildPiece.FURNACE
                || kind == BuildPiece.SLEEPING_BAG) && mode != DEMOLISH) {
            say(p, "Это нельзя повернуть или улучшить.");
            return;
        }
        if (kind.isDoor() && mode != DEMOLISH) {
            say(p, "Дверь нельзя повернуть или улучшить.");
            return;
        }
        if (mode == DEMOLISH) {
            BuildPieceEntity door = kind == BuildPiece.DOORWAY ? BuildLogic.doorIn(level, m) : (kind.isDoor() ? m : null);
            if (door != null) {
                if (!p.getAbilities().instabuild) {
                    giveBack(p, new ItemStack(doorItem(door.kind())));
                    if (door.hasLock()) {
                        giveBack(p, new ItemStack(CODE_LOCK.get()));
                    }
                }
                door.discard();
            }
            if (kind == BuildPiece.CHEST && !p.getAbilities().instabuild) {
                giveBack(p, new ItemStack(CHEST_ITEM.get()));
            }
            if (kind == BuildPiece.LADDER && !p.getAbilities().instabuild) {
                giveBack(p, new ItemStack(LADDER_ITEM.get()));
            }
            if (kind == BuildPiece.FURNACE && !p.getAbilities().instabuild) {
                giveBack(p, new ItemStack(FURNACE_ITEM.get()));
            }
            if (kind == BuildPiece.SLEEPING_BAG && !p.getAbilities().instabuild) {
                giveBack(p, new ItemStack(BAG_ITEM.get()));
            }
            for (BuildPieceEntity g : group) {
                g.discard();
            }
            level.playSound(null, c.x, c.y, c.z, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0F, 0.9F);
            BuildStability.check(level, c);
            return;
        }
        if (mode == UPGRADE || mode == UPGRADE_WOOD || mode == UPGRADE_STONE || mode == UPGRADE_METAL) {
            int nt = mode == UPGRADE ? tier + 1 : (mode == UPGRADE_WOOD ? 0 : (mode == UPGRADE_STONE ? 1 : 2));
            if (tier >= 2 || tier >= nt) {
                say(p, tier >= 2 ? "Улучшать больше некуда: это металл." : "Уровень уже не ниже выбранного.");
                return;
            }
            Item it = upgradeItem(nt);
            int cost = upgradeCost(kind, nt);
            if (!BuildLogic.free(p) && count(p, it) < cost) {
                say(p, "Не хватает: " + new ItemStack(it).getHoverName().getString() + " x" + cost);
                return;
            }
            if (!BuildLogic.free(p)) {
                take(p, it, cost);
            }
            for (BuildPieceEntity g : group) {
                g.discard();
            }
            BuildLogic.spawn(level, kind, ax, ay, az, m.rot(), owner, nt, -1.0F);
            level.playSound(null, c.x, c.y, c.z, nt == 0 ? SoundEvents.WOOD_PLACE
                    : (nt == 1 ? SoundEvents.STONE_PLACE : SoundEvents.ANVIL_PLACE),
                    SoundSource.BLOCKS, 1.0F, 1.0F);
            say(p, "Улучшено: " + BuildRaid.tierName(nt));
            return;
        }
        // rotate: stairs by a quarter turn, other pieces by a half turn; slabs have nothing to rotate
        if (kind.isSlab()) {
            return;
        }
        int rot = (m.rot() + (kind == BuildPiece.STAIRS ? 1 : 2)) & 3;
        BuildLogic.Target t = BuildLogic.target(kind, ax, ay, az, rot);
        if (!BuildLogic.fits(level, t, m.group())) {
            say(p, "Мешает блок или постройка.");
            return;
        }
        for (BuildPieceEntity g : group) {
            g.discard();
        }
        BuildLogic.spawn(level, kind, ax, ay, az, rot, owner, tier, hp);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 1.1F);
    }

    // ------------------------------------------------------------------------------------------ doors

    public static final double DOOR_REACH = 4.5D;

    private static BuildPieceEntity aimedDoor(ServerPlayer p) {
        BuildLogic.Hit h = BuildLogic.raycast(p.level(), p, DOOR_REACH);
        return h != null && h.ent != null && h.ent.kind().isDoor() ? h.ent : null;
    }

    private static boolean canBuildOn(ServerPlayer p, BuildPieceEntity e) {
        UUID o = e.owner();
        return o == null || o.equals(p.getUUID()) || p.getAbilities().instabuild || p.hasPermissions(2);
    }

    /** the item that a door of this kind gives back */
    private static Item doorItem(BuildPiece kind) {
        return kind == BuildPiece.MVK_DOOR ? MVK_DOOR.get()
                : (kind == BuildPiece.WOODEN_DOOR ? WOODEN_DOOR.get() : METAL_DOOR.get());
    }

    public static boolean isDoorItem(ItemStack s) {
        return s.is(METAL_DOOR.get()) || s.is(MVK_DOOR.get()) || s.is(WOODEN_DOOR.get());
    }

    /** the door goes into the single doorway you aim at (only your own) */
    private static void placeDoor(ServerPlayer p, ItemStack hand) {
        boolean mvk = hand.is(MVK_DOOR.get());
        boolean wood = hand.is(WOODEN_DOOR.get());
        if (!mvk && !wood && !hand.is(METAL_DOOR.get())) {
            return;
        }
        Level level = p.level();
        BuildLogic.Hit h = BuildLogic.raycast(level, p, HAMMER_REACH);
        if (h == null || h.ent == null || h.ent.kind() != BuildPiece.DOORWAY) {
            return;
        }
        BuildPieceEntity way = masterOf(BuildLogic.groupOf(level, h.ent), h.ent);
        if (!canBuildOn(p, way)) {
            say(p, "Это чужая постройка.");
            return;
        }
        if (BuildLogic.doorIn(level, way) != null) {
            say(p, "Здесь уже стоит дверь.");
            return;
        }
        BuildLogic.spawn(level, mvk ? BuildPiece.MVK_DOOR : (wood ? BuildPiece.WOODEN_DOOR : BuildPiece.DOOR),
                way.anchorX(), way.anchorY(), way.anchorZ(), way.rot(), p.getUUID(), wood ? 0 : 2, -1.0F);
        if (!p.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, way.anchorX(), way.anchorY() + 1.0D, way.anchorZ(),
                wood ? SoundEvents.WOOD_PLACE : SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
    }

    /** E: open / close the door. A locked door needs an authorised player */
    private static void toggleDoor(ServerPlayer p) {
        LootBagEntity bag = LootBagEntity.aimed(p.level(), p, DOOR_REACH);
        if (bag != null) {
            SimpleContainerHolder.open(p, bag);
            return;
        }
        BuildLogic.Hit ch = BuildLogic.raycast(p.level(), p, DOOR_REACH);
        if (ch != null && ch.ent != null && ch.ent.kind() == BuildPiece.CHEST) {
            openChest(p, ch.ent);
            return;
        }
        if (ch != null && ch.ent != null && ch.ent.kind() == BuildPiece.FURNACE) {
            openFurnace(p, ch.ent);
            return;
        }
        if (ch != null && ch.ent != null && ch.ent.kind() == BuildPiece.SLEEPING_BAG) {
            BagNet.openRename(p, ch.ent);
            return;
        }
        BuildPieceEntity d = aimedDoor(p);
        if (d == null) {
            return;
        }
        if (d.hasLock() && !d.isAuthorised(p.getUUID())) {
            say(p, "Дверь заперта. Нажми ПКМ и введи код.");
            return;
        }
        d.setOpen(!d.isOpen());
        p.level().playSound(null, d.getX(), d.getY() + 1.0D, d.getZ(),
                d.kind() == BuildPiece.WOODEN_DOOR
                        ? (d.isOpen() ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE)
                        : (d.isOpen() ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE),
                SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    public static final String CHEST_TITLE_KEY = "gui.rustinventory.big_chest";

    /** F on the large box: open its contents (6 rows, shown with the loot screen on the client) */
    private static void openChest(ServerPlayer p, BuildPieceEntity c) {
        net.minecraft.world.SimpleContainer inv = c.chest();
        p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, pinv, pl) -> net.minecraft.world.inventory.ChestMenu.sixRows(id, pinv, inv),
                Component.translatableWithFallback(CHEST_TITLE_KEY, "Большой деревянный сундук")));
        p.level().playSound(null, c.getX(), c.getY() + 0.5D, c.getZ(), SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.8F,
                0.9F);
    }

    /** F on the furnace: its own menu (fuel, ore, results, on / off) */
    private static void openFurnace(ServerPlayer p, BuildPieceEntity f) {
        net.minecraftforge.network.NetworkHooks.openScreen(p, new net.minecraft.world.SimpleMenuProvider(
                (id, pinv, pl) -> new FurnaceMenu(id, pinv, f),
                Component.translatableWithFallback(FURNACE_TITLE_KEY, "Печь")), buf -> {
                });
        p.level().playSound(null, f.getX(), f.getY() + 0.8D, f.getZ(), SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.BLOCKS, 0.5F, 0.7F);
    }

    /** right click with the sleeping bag in the hand: lay it on a plate or a grass block (5 bags per player) */
    private static void placeBag(ServerPlayer p, ItemStack hand) {
        if (!hand.is(BAG_ITEM.get()) || p.getServer() == null) {
            return;
        }
        BagRegistry reg = BagRegistry.get(p.getServer());
        if (reg.count(p.getUUID()) >= BagRegistry.MAX) {
            say(p, "Можно поставить не больше " + BagRegistry.MAX + " спальных мешков.");
            return;
        }
        Level level = p.level();
        BuildLogic.Target t = BuildLogic.computeBag(level, p);
        if (t == null) {
            say(p, "Спальный мешок кладут на фундамент, перекрытие или блок травы.");
            return;
        }
        if (!t.fits) {
            say(p, "Здесь не получится: мешает блок или постройка.");
            return;
        }
        long group = BuildLogic.spawn(level, BuildPiece.SLEEPING_BAG, t.cx, t.y, t.cz, t.rot, p.getUUID());
        reg.add(new BagRegistry.Bag(group, p.getUUID(), level.dimension().location().toString(), t.cx, t.y, t.cz,
                "Спальный мешок " + (reg.count(p.getUUID()) + 1)));
        if (!p.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, t.cx, t.y, t.cz, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
    }

    /** right click with the furnace in the hand: put it on the plate you aim at */
    private static void placeFurnace(ServerPlayer p, ItemStack hand) {
        if (!hand.is(FURNACE_ITEM.get())) {
            return;
        }
        Level level = p.level();
        BuildLogic.Target t = BuildLogic.computeFurnace(level, p);
        if (t == null) {
            say(p, "Печь ставится на фундамент или перекрытие.");
            return;
        }
        if (!t.fits) {
            say(p, "Мешает блок или постройка.");
            return;
        }
        BuildLogic.spawn(level, BuildPiece.FURNACE, t.cx, t.y, t.cz, t.rot, p.getUUID());
        if (!p.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, t.cx, t.y, t.cz, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    /** opening the loot bag */
    private static final class SimpleContainerHolder {
        static void open(ServerPlayer p, LootBagEntity bag) {
            net.minecraft.world.SimpleContainer inv = bag.contents();
            p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, pinv, pl) -> net.minecraft.world.inventory.ChestMenu.sixRows(id, pinv, inv),
                    Component.translatableWithFallback(LootBagEntity.TITLE_KEY, "Мешок с лутом")));
        }
    }

    /** right click with the wall ladder in the hand: hang it on the wall you aim at */
    private static void placeLadder(ServerPlayer p, ItemStack hand) {
        if (!hand.is(LADDER_ITEM.get())) {
            return;
        }
        Level level = p.level();
        BuildLogic.Target t = BuildLogic.computeLadder(level, p);
        if (t == null) {
            say(p, "Лестница вешается на стену или фундамент.");
            return;
        }
        if (!t.fits) {
            say(p, "Мешает блок или постройка.");
            return;
        }
        BuildLogic.spawn(level, BuildPiece.LADDER, t.cx, t.y, t.cz, t.rot, p.getUUID());
        if (!p.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, t.cx, t.y + 1.0D, t.cz, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 1.1F);
    }

    /** right click with the large box in the hand: put it on the plate you aim at */
    private static void placeChest(ServerPlayer p, ItemStack hand) {
        if (!hand.is(CHEST_ITEM.get())) {
            return;
        }
        Level level = p.level();
        BuildLogic.Target t = BuildLogic.computeChest(level, p);
        if (t == null) {
            say(p, "Сундук ставится на фундамент или перекрытие.");
            return;
        }
        if (!t.fits) {
            say(p, "Мешает блок или постройка.");
            return;
        }
        BuildLogic.spawn(level, BuildPiece.CHEST, t.cx, t.y, t.cz, t.rot, p.getUUID());
        if (!p.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, t.cx, t.y, t.cz, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    /** right click with a code lock in the hand: install it (first the master code is typed) */
    private static void lockRequest(ServerPlayer p, ItemStack hand) {
        BuildPieceEntity d = aimedDoor(p);
        if (d == null || !hand.is(CODE_LOCK.get()) || d.hasLock()) {
            return;
        }
        if (!canBuildOn(p, d)) {
            say(p, "Это чужая дверь.");
            return;
        }
        CH.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new OpenMsg(d.getId(), 0));
    }

    /**
     * right click on a door: the keypad of a locked door when you have no access yet; otherwise the MVK door
     * opens / closes its window (the shell)
     */
    private static void keypadRequest(ServerPlayer p) {
        BuildPieceEntity d = aimedDoor(p);
        if (d == null) {
            return;
        }
        if (d.hasLock() && !d.isAuthorised(p.getUUID())) {
            CH.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new OpenMsg(d.getId(), 1));
            return;
        }
        if (d.kind() == BuildPiece.MVK_DOOR) {
            d.setWindowOpen(!d.isWindowOpen());
            p.level().playSound(null, d.getX(), d.getY() + 1.4D, d.getZ(),
                    d.isWindowOpen() ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                    SoundSource.BLOCKS, 1.0F, 1.0F);
        } else if (d.hasLock()) {
            say(p, "У тебя есть доступ. Дверь открывается на F.");
        }
    }

    private static void code(ServerPlayer p, CodeMsg m) {
        if (m.code() == null || !m.code().matches("\\d{4}")) {
            return;
        }
        net.minecraft.world.entity.Entity en = p.level().getEntity(m.entityId());
        if (!(en instanceof BuildPieceEntity d) || !d.kind().isDoor() || p.distanceToSqr(d) > 49.0D) {
            return;
        }
        if (m.mode() == 0) {
            ItemStack hand = p.getMainHandItem();
            if (d.hasLock() || !hand.is(CODE_LOCK.get()) || !canBuildOn(p, d)) {
                return;
            }
            d.installLock(m.code(), p.getUUID());
            if (!p.getAbilities().instabuild) {
                hand.shrink(1);
            }
            p.level().playSound(null, d.getX(), d.getY() + 1.0D, d.getZ(), SoundEvents.IRON_DOOR_CLOSE,
                    SoundSource.BLOCKS, 1.0F, 1.4F);
            say(p, "Кодовый замок установлен. Мастер-код: " + m.code());
        } else if (d.hasLock()) {
            if (d.codeMatches(m.code())) {
                d.authorise(p.getUUID());
                p.level().playSound(null, d.getX(), d.getY() + 1.0D, d.getZ(), SoundEvents.NOTE_BLOCK_CHIME.get(),
                        SoundSource.BLOCKS, 1.0F, 1.5F);
                say(p, "Код принят. Дверь открывается на F.");
            } else {
                p.level().playSound(null, d.getX(), d.getY() + 1.0D, d.getZ(), SoundEvents.NOTE_BLOCK_BASS.get(),
                        SoundSource.BLOCKS, 1.0F, 0.6F);
                say(p, "§cНеверный код.");
            }
        }
    }

    private static void giveBack(ServerPlayer p, ItemStack st) {
        if (!p.getInventory().add(st)) {
            p.drop(st, false);
        }
    }

    private static void stickC4(ServerPlayer p, ItemStack c4) {
        Level level = p.level();
        if (p.getCooldowns().isOnCooldown(c4.getItem())) {
            return;
        }
        BuildLogic.Hit h = BuildLogic.raycast(level, p, C4_REACH);
        if (h == null || h.ent == null) {
            return;
        }
        int kind = chargeKind(c4);
        p.getCooldowns().addCooldown(c4.getItem(), 12);
        if (!p.getAbilities().instabuild) {
            c4.shrink(1);
        }
        C4Entity e = C4.get().create(level);
        if (e == null) {
            return;
        }
        Vec3 n = new Vec3(h.face.getStepX(), h.face.getStepY(), h.face.getStepZ()).scale(0.12D);
        e.setPos(h.pos.x + n.x, h.pos.y + n.y, h.pos.z + n.z);
        e.attach(h.ent.group());
        e.setKind(kind);
        e.setFace(h.face);
        level.addFreshEntity(e);
        if (kind == 2) {
            level.playSound(null, e.getX(), e.getY(), e.getZ(), TreeSystem.SATCHEL_STICK.get(), SoundSource.BLOCKS,
                    1.0F, 1.0F);
        }
    }
}
