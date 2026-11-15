package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * JEG guns use a 3D (GeckoLib) model everywhere. For the guns listed here the inventory / hotbar / menus show a flat
 * icon instead (item_gunicon_*.json + icon_gun_*.png); in the hand, on the ground and in frames the 3D model stays.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GunIcons {
    /** namespace:id of every item that shows a flat icon in the GUI (files item_gunicon_<id>.json, icon_gun_<id>.png) */
    private static final String[] GUNS = {"jeg:dummy_tommy", "jeg:double_barrel_shotgun", "jeg:revolver",
            "jeg:rocket_launcher", "jeg:rusty_striker", "jeg:assault_rifle", "jeg:custom_smg",
            "jeg:bolt_action_rifle", "jeg:waterpipe_shotgun", "jeg:light_machine_gun", "jeg:semi_auto_rifle",
            "jeg:semi_auto_pistol", "jeg:pump_shotgun", "minecraft:wooden_pickaxe", "minecraft:iron_pickaxe",
            "minecraft:stone_pickaxe", "minecraft:stone_axe", "minecraft:netherite_pickaxe",
            "minecraft:netherite_axe", "minecraft:iron_axe", "minecraft:rabbit_hide", "minecraft:dragon_breath"};

    private GunIcons() {
    }

    private static ResourceLocation iconId(String gun) {
        return new ResourceLocation(RustInventoryMod.MODID, "item/gunicon_" + gun.substring(gun.indexOf(':') + 1));
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional e) {
        for (String g : GUNS) {
            e.register(iconId(g));
        }
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult e) {
        var models = e.getModels();
        for (String g : GUNS) {
            ModelResourceLocation key = new ModelResourceLocation(new ResourceLocation(g), "inventory");
            BakedModel orig = models.get(key);
            BakedModel icon = models.get(iconId(g));
            if (orig != null && icon != null) {
                models.put(key, new Wrapper(orig, icon));
            }
        }
    }

    private static final class Wrapper extends BakedModelWrapper<BakedModel> {
        private final BakedModel icon;

        Wrapper(BakedModel orig, BakedModel icon) {
            super(orig);
            this.icon = icon;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext ctx, PoseStack ps, boolean leftHand) {
            if (ctx == ItemDisplayContext.GUI) {
                return this.icon.applyTransform(ctx, ps, leftHand);
            }
            return super.applyTransform(ctx, ps, leftHand);
        }

        @Override
        public boolean usesBlockLight() {
            return false; // flat icon lighting in the GUI
        }
    }
}
