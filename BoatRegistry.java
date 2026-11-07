package com.rustinv;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class BoatRegistry {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, RustInventoryMod.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, RustInventoryMod.MODID);

    public static final RegistryObject<EntityType<RustBoat>> BOAT = ENTITIES.register("boat",
            () -> EntityType.Builder.<RustBoat>of(RustBoat::new, MobCategory.MISC)
                    .sized(RustBoat.W, RustBoat.H).clientTrackingRange(10).updateInterval(2).fireImmune()
                    .build("rustinventory:boat"));

    public static final RegistryObject<MenuType<BoatMenu>> BOAT_MENU = MENUS.register("boat",
            () -> IForgeMenuType.create((id, inv, buf) -> {
                var e = inv.player.level().getEntity(buf.readVarInt());
                return new BoatMenu(id, inv, e instanceof RustBoat b ? b : null);
            }));

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, RustInventoryMod.MODID);
    public static final DeferredRegister<Item> BLOCK_ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RustInventoryMod.MODID);
    public static final RegistryObject<Block> CLOTH_BUSH = BLOCKS.register("cloth_bush", ClothBushBlock::new);
    public static final RegistryObject<Item> CLOTH_BUSH_ITEM = BLOCK_ITEMS.register("cloth_bush",
            () -> new BlockItem(CLOTH_BUSH.get(), new Item.Properties()));

    public static final DeferredRegister<BlockEntityType<?>> BES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, RustInventoryMod.MODID);
    public static final RegistryObject<Block> CRATE = BLOCKS.register("loot_crate", LootCrateBlock::new);
    public static final RegistryObject<Item> CRATE_ITEM = BLOCK_ITEMS.register("loot_crate", () -> new BlockItem(CRATE.get(), new Item.Properties()));
    public static final RegistryObject<Block> MILITARY = BLOCKS.register("military_crate", MilitaryCrateBlock::new);
    public static final RegistryObject<Item> MILITARY_ITEM = BLOCK_ITEMS.register("military_crate", () -> new BlockItem(MILITARY.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<LootCrateBE>> CRATE_BE = BES.register("loot_crate",
            () -> BlockEntityType.Builder.of(LootCrateBE::new, CRATE.get(), MILITARY.get()).build(null));
    public static final RegistryObject<MenuType<CrateMenu>> CRATE_MENU = MENUS.register("loot_crate",
            () -> IForgeMenuType.create((id, inv, buf) -> new CrateMenu(id, inv)));

    public static final RegistryObject<Block> RECYCLER = BLOCKS.register("recycler", RecyclerBlock::new);
    public static final RegistryObject<Item> RECYCLER_ITEM = BLOCK_ITEMS.register("recycler", () -> new BlockItem(RECYCLER.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<RecyclerBE>> RECYCLER_BE = BES.register("recycler",
            () -> BlockEntityType.Builder.of(RecyclerBE::new, RECYCLER.get()).build(null));
    public static final RegistryObject<MenuType<RecyclerMenu>> RECYCLER_MENU = MENUS.register("recycler",
            () -> IForgeMenuType.create((id, inv, buf) -> new RecyclerMenu(id, inv)));

    private BoatRegistry() {
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        MENUS.register(bus);
        BLOCKS.register(bus);
        BES.register(bus);
        BLOCK_ITEMS.register(bus);
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Client {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(BOAT.get(), BoatRenderer::new);
        }

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                MenuScreens.register(BOAT_MENU.get(), BoatScreen::new);
                MenuScreens.register(CRATE_MENU.get(), CrateScreen::new);
                MenuScreens.register(RECYCLER_MENU.get(), RecyclerScreen::new);
            });
        }
    }
}
