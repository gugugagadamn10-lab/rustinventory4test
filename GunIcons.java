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
    private static final String[] GUNS = {"dummy_tommy", "double_barrel_shotgun", "revolver", "rocket_launcher",
            "rusty_striker", "assault_rifle", "custom_smg", "bolt_action_rifle"};

    private GunIcons() {
    }

    private static ResourceLocation iconId(String gun) {
        return new ResourceLocation(RustInventoryMod.MODID, "item/gunicon_" + gun);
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
            ModelResourceLocation key = new ModelResourceLocation(new ResourceLocation("jeg", g), "inventory");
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
