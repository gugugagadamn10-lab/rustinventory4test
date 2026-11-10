package com.rustinv;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Building: the Building Plan (aim, pick a piece on the wheel, left click places it) and the Mallet / Hammer
 * (right click on a piece rotates it, sneak + right click removes it).
 * Pieces are entities with a solid box, not blocks: placing one never replaces or breaks a block (grass stays).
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

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "build"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** op 0: place the selected piece, op 1: select piece number val */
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

    // ------------------------------------------------------------------------------------------ server

    private static void handle(ServerPlayer p, Msg m) {
        ItemStack plan = p.getMainHandItem();
        if (!plan.is(PLAN.get())) {
            return;
        }
        if (m.op() == 1) {
            plan.getOrCreateTag().putInt("Piece", Math.floorMod(m.val(), BuildPiece.values().length));
            return;
        }
        if (m.op() != 0) {
            return;
        }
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

    /** hammer: right click on a piece */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !(e.getTarget() instanceof BuildPieceEntity piece)) {
            return;
        }
        if (!e.getEntity().getMainHandItem().is(HAMMER.get())) {
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        Level level = e.getLevel();
        if (level.isClientSide) {
            return;
        }
        var p = e.getEntity();
        UUID owner = piece.owner();
        boolean mine = owner == null || owner.equals(p.getUUID()) || p.getAbilities().instabuild
                || p.hasPermissions(2);
        if (!mine) {
            p.displayClientMessage(Component.translatableWithFallback("build.rustinventory.not_yours",
                    "Эта постройка чужая."), true);
            return;
        }
        List<BuildPieceEntity> group = BuildLogic.groupOf(level, piece);
        if (p.isShiftKeyDown()) {
            for (BuildPieceEntity g : group) {
                g.discard();
            }
            level.playSound(null, piece.anchorX(), piece.anchorY(), piece.anchorZ(), SoundEvents.WOOD_BREAK,
                    SoundSource.BLOCKS, 1.0F, 0.9F);
            return;
        }
        // rotate: stairs by a quarter turn, other pieces by a half turn (only changes how they look / face)
        BuildPiece kind = piece.kind();
        if (kind.isSlab()) {
            return;
        }
        int step = kind == BuildPiece.STAIRS ? 1 : 2;
        int rot = (piece.rot() + step) & 3;
        BuildLogic.Target t = BuildLogic.target(kind, piece.anchorX(), piece.anchorY(), piece.anchorZ(), rot);
        if (!BuildLogic.fits(level, t, piece.group())) {
            return;
        }
        UUID own = owner;
        for (BuildPieceEntity g : group) {
            g.discard();
        }
        BuildLogic.spawn(level, kind, piece.anchorX(), piece.anchorY(), piece.anchorZ(), rot, own);
        level.playSound(null, piece.anchorX(), piece.anchorY(), piece.anchorZ(), SoundEvents.WOOD_PLACE,
                SoundSource.BLOCKS, 1.0F, 1.1F);
    }
}
