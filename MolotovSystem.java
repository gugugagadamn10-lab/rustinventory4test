package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The Molotov cocktail: the item, the thrown bottle (MolotovEntity), the fire it leaves (MolotovFireEntity) and the
 * sound. All the numbers of the mechanic live here, so balancing is done in one place.
 *
 * Damage to buildings is fixed: one molotov deals (max HP of the piece / molotovsNeeded) in total over the whole burn,
 * split into STRUCTURE_HITS equal portions, so N molotovs destroy the piece exactly.
 */
public final class MolotovSystem {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS,
            RustInventoryMod.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister
            .create(ForgeRegistries.ENTITY_TYPES, RustInventoryMod.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,
            RustInventoryMod.MODID);

    // ---------------------------------------------------------------------------------------------- flight
    /** the bottle never flies farther than this (blocks, horizontally): after it, it falls straight down */
    public static final double MAX_RANGE = 8.0D;
    public static final float THROW_SPEED = 1.0F;
    public static final float GRAVITY = 0.05F;
    /** ticks before the next molotov can be thrown */
    public static final int COOLDOWN = 20;

    // ---------------------------------------------------------------------------------------------- fire
    /** the fire burns 20 seconds */
    public static final int FIRE_TICKS = 400;
    /** the fire damages buildings every STRUCTURE_INTERVAL ticks: 400 / 10 = 40 equal portions */
    public static final int STRUCTURE_INTERVAL = 10;
    public static final int STRUCTURE_HITS = FIRE_TICKS / STRUCTURE_INTERVAL;
    /** a player standing in the fire loses PLAYER_DAMAGE every PLAYER_INTERVAL ticks (2 hit points = 1 heart per second) */
    public static final int PLAYER_INTERVAL = 20;
    public static final float PLAYER_DAMAGE = 2.0F;

    // ---------------------------------------------------------------------------------------------- balance
    // how many molotovs destroy a piece (0 = the fire does not hurt it)
    public static final int NEED_STRAW = 1;
    public static final int NEED_WOOD = 4;
    public static final int NEED_WOODEN_DOOR = 2;
    public static final int NEED_CHEST = 2;
    public static final int NEED_SLEEPING_BAG = 1;
    public static final int NEED_LADDER = 1;

    public static final RegistryObject<Item> MOLOTOV = ITEMS.register("molotov",
            () -> new MolotovItem(new Item.Properties().stacksTo(8)));

    public static final RegistryObject<EntityType<MolotovEntity>> THROWN = ENTITIES.register("molotov",
            () -> EntityType.Builder.<MolotovEntity>of(MolotovEntity::new, MobCategory.MISC).sized(0.25F, 0.25F)
                    .clientTrackingRange(4).updateInterval(10).noSave().build("rustinventory:molotov"));

    /** the hit box (1.8 x 1.9 blocks) is the size of the flames of the firemolik model; it is not visible and solid for nobody */
    public static final RegistryObject<EntityType<MolotovFireEntity>> FIRE = ENTITIES.register("molotov_fire",
            () -> EntityType.Builder.<MolotovFireEntity>of(MolotovFireEntity::new, MobCategory.MISC)
                    .sized(1.8F, 1.9F).fireImmune().clientTrackingRange(8).updateInterval(20)
                    .setShouldReceiveVelocityUpdates(false).noSave().build("rustinventory:molotov_fire"));

    public static final RegistryObject<SoundEvent> EXPLOSION = SOUNDS.register("molotov.explosion",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(RustInventoryMod.MODID,
                    "molotov.explosion")));

    private MolotovSystem() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(MolotovSystem::addToTab);
    }

    private static void addToTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) {
            e.accept(MOLOTOV);
        }
    }

    /**
     * How many molotovs destroy this piece. Only wooden things burn: straw, wooden building parts, wooden doors and the
     * wooden furniture (chest, sleeping bag, ladder). Stone, metal, the metal doors and the furnace do not.
     */
    public static int molotovsNeeded(BuildPieceEntity p) {
        switch (p.kind()) {
            case WOODEN_DOOR:
                return NEED_WOODEN_DOOR;
            case CHEST:
                return NEED_CHEST;
            case SLEEPING_BAG:
                return NEED_SLEEPING_BAG;
            case LADDER:
                return NEED_LADDER;
            case DOOR:
            case MVK_DOOR:
            case FURNACE:
                return 0;
            default:
                break;
        }
        int tier = p.tier();
        if (tier < 0) {
            return NEED_STRAW;
        }
        return tier == 0 ? NEED_WOOD : 0;
    }
}
