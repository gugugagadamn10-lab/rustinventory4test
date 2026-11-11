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
    public static final RegistryObject<EntityType<BuildPieceEntity>> PIECE = ENTITIES.register("build_piece",
            () -> EntityType.Builder.<BuildPieceEntity>of(BuildPieceEntity::new, MobCategory.MISC).sized(0.5F, 0.5F)
                    .clientTrackingRange(10).updateInterval(20).setShouldReceiveVelocityUpdates(false).fireImmune()
                    .build("rustinventory:build_piece"));
    public static final RegistryObject<EntityType<C4Entity>> C4 = ENTITIES.register("placed_c4",
            () -> EntityType.Builder.<C4Entity>of(C4Entity::new, MobCategory.MISC).sized(0.4F, 0.4F)
                    .clientTrackingRange(8).updateInterval(20).setShouldReceiveVelocityUpdates(false).fireImmune()
                    .build("rustinventory:placed_c4"));

    /** hammer modes */
    public static final int ROTATE = 0;
    public static final int UPGRADE = 1;
    public static final int DEMOLISH = 2;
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

    private BuildSystem() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        BuildSounds.SOUNDS.register(modBus);
        modBus.addListener(BuildSystem::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(HAMMER);
            e.accept(PLAN);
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

    public static boolean isC4(ItemStack s) {
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(s.getItem());
        return k != null && k.getNamespace().equals("jeg") && k.getPath().equals("explosive_charge");
    }

    // ------------------------------------------------------------------------------------------ upgrade costs

    /** what upgrading a piece to this tier costs: stone = cobblestone, metal = iron ingots ("metal fragments") */
    public static Item upgradeItem(int tier) {
        return tier == 1 ? Items.COBBLESTONE : Items.IRON_INGOT;
    }

    public static int upgradeCost(BuildPiece piece, int tier) {
        return tier == 1 ? piece.cost * 3 : piece.cost * 2;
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
                    hand.getOrCreateTag().putInt("Mode", Math.floorMod(m.val(), 3));
                }
            }
            case 3 -> {
                if (hand.is(HAMMER.get())) {
                    hammer(p, hand);
                }
            }
            case 4 -> {
                if (isC4(hand)) {
                    stickC4(p, hand);
                }
            }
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
        BuildLogic.spawn(level, piece, t.cx, t.y, t.cz, t.rot, p.getUUID());
        level.playSound(null, t.cx, t.y, t.cz, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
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
        if (mode == DEMOLISH) {
            for (BuildPieceEntity g : group) {
                g.discard();
            }
            level.playSound(null, c.x, c.y, c.z, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0F, 0.9F);
            return;
        }
        if (mode == UPGRADE) {
            if (tier >= 2) {
                say(p, "Улучшать больше некуда: это металл.");
                return;
            }
            int nt = tier + 1;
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
            level.playSound(null, c.x, c.y, c.z, nt == 1 ? SoundEvents.STONE_PLACE : SoundEvents.ANVIL_PLACE,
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

    private static void stickC4(ServerPlayer p, ItemStack c4) {
        Level level = p.level();
        if (p.getCooldowns().isOnCooldown(c4.getItem())) {
            return;
        }
        BuildLogic.Hit h = BuildLogic.raycast(level, p, C4_REACH);
        if (h == null || h.ent == null) {
            return;
        }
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
        level.addFreshEntity(e);
    }
}
