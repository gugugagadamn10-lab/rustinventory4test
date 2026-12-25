package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Consumer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The salvaged axe: an axe like the netherite one (the same damage, speed and tier), with a model with hands that is
 * animated in the first person (geo/salvaged_axe.geo.json, animations/salvaged_axe.animation.json). The animations are
 * played by the client, when the player takes the axe (draw) or hits (udar / udar2 at random, miss in the air).
 */
public class SalvagedAxeItem extends AxeItem implements GeoItem {
    public static final String CONTROLLER = "main";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public SalvagedAxeItem(Properties props) {
        super(Tiers.NETHERITE, 5.0F, -3.0F, props);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // the controller plays nothing by itself: the animations are triggered by name (playClient)
        controllers.add(new AnimationController<>(this, CONTROLLER, 0, state -> PlayState.STOP)
                .triggerableAnim("draw", RawAnimation.begin().thenPlay("draw"))
                .triggerableAnim("udar", RawAnimation.begin().thenPlay("udar"))
                .triggerableAnim("udar2", RawAnimation.begin().thenPlay("udar2"))
                .triggerableAnim("miss", RawAnimation.begin().thenPlay("miss")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /** client only: starts an animation of the axe the player holds */
    public void playClient(ItemStack stack, String animation) {
        this.getAnimatableInstanceCache().getManagerForId(GeoItem.getId(stack)).tryTriggerAnimation(CONTROLLER,
                animation);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private SalvagedAxeRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new SalvagedAxeRenderer();
                }
                return this.renderer;
            }

            /** no swing and no bobbing of the vanilla hand: the animations of the model do all the moving */
            @Override
            public boolean applyForgeHandTransform(PoseStack ps, LocalPlayer player, HumanoidArm arm,
                    ItemStack stack, float partialTick, float equipProcess, float swingProcess) {
                int side = arm == HumanoidArm.RIGHT ? 1 : -1;
                ps.translate(side * 0.56F, -0.52F, -0.72F);
                return true;
            }
        });
    }
}
