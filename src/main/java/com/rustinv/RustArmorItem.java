package com.rustinv;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

public class RustArmorItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final String set;
    private final String texture;
    private final WearSlot wear;
    private final EnumSet<WearSlot> blocked = EnumSet.noneOf(WearSlot.class);

    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props) {
        this(material, type, props, "rust_armor");
    }

    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props, String set) {
        this(material, type, props, set, set, null);
    }

    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props,
                         String set, String texture, WearSlot wear) {
        super(material, type, props);
        this.set = set;
        this.texture = texture;
        if (wear != null) {
            this.wear = wear;
        } else {
            this.wear = switch (type) {
                case HELMET -> WearSlot.HEAD;
                case CHESTPLATE -> WearSlot.CHEST;
                case LEGGINGS -> WearSlot.LEGS;
                default -> WearSlot.FEET;
            };
        }
    }

    public RustArmorItem blocking(WearSlot... slots) {
        Collections.addAll(blocked, slots);
        return this;
    }

    public Set<WearSlot> blockedSlots() {
        return blocked;
    }

    public WearSlot wearSlot() {
        return wear;
    }

    /** Segment of the character model this item protects (derived from the clothing slot). */
    public ArmorSegment segment() {
        return wear.segment();
    }

    /** Armor this item gives to its segment (= material protection for the item type). */
    public int segmentArmor() {
        return getDefense();
    }

    public String geoName() {
        return set;
    }

    public String textureName() {
        return texture;
    }

    /**
     * Segment armor replaces the vanilla armor attribute: the ARMOR modifier is removed here and
     * SegmentArmor applies the value of the segment that was actually hit. Toughness/knockback stay.
     */
    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> base = super.getDefaultAttributeModifiers(slot);
        if (!base.containsKey(Attributes.ARMOR)) {
            return base;
        }
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        base.entries().forEach(e -> {
            if (e.getKey() != Attributes.ARMOR) {
                builder.put(e.getKey(), e.getValue());
            }
        });
        return builder.build();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        WearSlot target = WearManager.targetSlot(player, player.getItemInHand(hand));
        if (WearManager.conflict(player, target, player.getItemInHand(hand))) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        Component.translatable("gui.rustinventory.conflict").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        if (target != null && target.isExtra()) {
            if (!level.isClientSide) {
                WearManager.equipExtra(player, hand, target);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("gui.rustinventory.slot." + wear.id).withStyle(ChatFormatting.GRAY));
        int armor = segmentArmor();
        if (armor > 0) {
            tooltip.add(Component.translatable("tooltip.rustinventory.segment_armor",
                    Component.translatable("gui.rustinventory.segment." + segment().id), armor)
                    .withStyle(ChatFormatting.BLUE));
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return "rustinventory:textures/armor/" + texture + ".png";
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private GeoArmorRenderer<?> renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                          EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) {
                    renderer = new RustArmorRenderer(set, texture);
                }
                renderer.prepForRender(entity, stack, slot, original);
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
