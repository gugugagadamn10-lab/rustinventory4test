package com.rustinv;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Footsteps: the vanilla step sounds of every block type are replaced (on the server, so everybody gets them, and on the
 * client for the own steps) by our sounds of the material group. The events have a range of 26 blocks (vanilla 16) and are
 * louder, the file of the group is picked at random by sounds.json.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class StepSounds {
    /** vanilla step volume is 0.15 */
    private static final float LOUDER = 3.3F;
    /** index in TreeSystem.STEP_GROUPS: grass, gravel, sand, stone, wood, cloth */
    private static final Map<String, Integer> MAP = new HashMap<>();

    static {
        MAP.put("block.grass.step", 0);
        MAP.put("block.moss.step", 0);
        MAP.put("block.moss_carpet.step", 0);
        MAP.put("block.azalea_leaves.step", 0);
        MAP.put("block.flowering_azalea.step", 0);
        MAP.put("block.vine.step", 0);
        MAP.put("block.weeping_vines.step", 0);
        MAP.put("block.twisting_vines.step", 0);
        MAP.put("block.cave_vines.step", 0);
        MAP.put("block.hanging_roots.step", 0);
        MAP.put("block.sweet_berry_bush.step", 0);
        MAP.put("block.nether_sprouts.step", 0);
        MAP.put("block.roots.step", 0);
        MAP.put("block.fungus.step", 0);
        MAP.put("block.wart_block.step", 0);
        MAP.put("block.nether_wart.step", 0);
        MAP.put("block.big_dripleaf.step", 0);
        MAP.put("block.small_dripleaf.step", 0);
        MAP.put("block.spore_blossom.step", 0);
        MAP.put("block.azalea.step", 0);
        MAP.put("block.crop.step", 0);
        MAP.put("block.bamboo_sapling.step", 0);
        MAP.put("block.lily_pad.step", 0);
        MAP.put("block.gravel.step", 1);
        MAP.put("block.rooted_dirt.step", 1);
        MAP.put("block.mud.step", 1);
        MAP.put("block.muddy_mangrove_roots.step", 1);
        MAP.put("block.mangrove_roots.step", 1);
        MAP.put("block.soul_soil.step", 1);
        MAP.put("block.clay.step", 1);
        MAP.put("block.dirt.step", 1);
        MAP.put("block.podzol.step", 1);
        MAP.put("block.coarse_dirt.step", 1);
        MAP.put("block.packed_mud.step", 1);
        MAP.put("block.sand.step", 2);
        MAP.put("block.soul_sand.step", 2);
        MAP.put("block.suspicious_sand.step", 2);
        MAP.put("block.stone.step", 3);
        MAP.put("block.deepslate.step", 3);
        MAP.put("block.deepslate_bricks.step", 3);
        MAP.put("block.deepslate_tiles.step", 3);
        MAP.put("block.polished_deepslate.step", 3);
        MAP.put("block.tuff.step", 3);
        MAP.put("block.calcite.step", 3);
        MAP.put("block.basalt.step", 3);
        MAP.put("block.netherrack.step", 3);
        MAP.put("block.nether_bricks.step", 3);
        MAP.put("block.bone_block.step", 3);
        MAP.put("block.copper.step", 3);
        MAP.put("block.metal.step", 3);
        MAP.put("block.anvil.step", 3);
        MAP.put("block.amethyst_block.step", 3);
        MAP.put("block.netherite_block.step", 3);
        MAP.put("block.lodestone.step", 3);
        MAP.put("block.chain.step", 3);
        MAP.put("block.dripstone_block.step", 3);
        MAP.put("block.pointed_dripstone.step", 3);
        MAP.put("block.mud_bricks.step", 3);
        MAP.put("block.ancient_debris.step", 3);
        MAP.put("block.nether_ore.step", 3);
        MAP.put("block.gilded_blackstone.step", 3);
        MAP.put("block.nylium.step", 3);
        MAP.put("block.glass.step", 3);
        MAP.put("block.lantern.step", 3);
        MAP.put("block.stem.step", 3);
        MAP.put("block.shroomlight.step", 3);
        MAP.put("block.sculk.step", 3);
        MAP.put("block.sculk_catalyst.step", 3);
        MAP.put("block.sculk_shrieker.step", 3);
        MAP.put("block.sculk_sensor.step", 3);
        MAP.put("block.froglight.step", 3);
        MAP.put("block.coral_block.step", 3);
        MAP.put("block.honey_block.step", 3);
        MAP.put("block.slime_block.step", 3);
        MAP.put("block.ice.step", 3);
        MAP.put("block.wood.step", 4);
        MAP.put("block.nether_wood.step", 4);
        MAP.put("block.cherry_wood.step", 4);
        MAP.put("block.bamboo_wood.step", 4);
        MAP.put("block.ladder.step", 4);
        MAP.put("block.scaffolding.step", 4);
        MAP.put("block.bamboo.step", 4);
        MAP.put("block.chiseled_bookshelf.step", 4);
        MAP.put("block.wool.step", 5);
        MAP.put("block.snow.step", 5);
        MAP.put("block.powder_snow.step", 5);
        MAP.put("block.cherry_leaves.step", 5);
    }

    private StepSounds() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void atPos(PlayLevelSoundEvent.AtPosition e) {
        swap(e);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void atEntity(PlayLevelSoundEvent.AtEntity e) {
        swap(e);
    }

    private static void swap(PlayLevelSoundEvent e) {
        Holder<SoundEvent> h = e.getSound();
        if (h == null) {
            return;
        }
        net.minecraft.resources.ResourceLocation id = h.value().getLocation();
        if (!"minecraft".equals(id.getNamespace())) {
            return;
        }
        Integer g = MAP.get(id.getPath());
        if (g == null) {
            return;
        }
        e.setSound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TreeSystem.STEPS.get(g).get()));
        e.setNewVolume(Math.min(1.0F, e.getNewVolume() * LOUDER));
    }
}
