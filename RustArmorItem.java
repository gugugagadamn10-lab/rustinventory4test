package com.rustinv;

import java.util.function.Consumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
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
    private int armorPoints = 0;
    private final java.util.EnumSet<WearSlot> blocked = java.util.EnumSet.noneOf(WearSlot.class);

    /** Slots that can't be worn together with this item (e.g. a full helmet blocks the face mask). */
    public RustArmorItem blocking(WearSlot... slots) {
        java.util.Collections.addAll(this.blocked, slots);
        return this;
    }

    /** Armor this item gives to its body segment (the vanilla armor attribute is not used). */
    public RustArmorItem armor(int points) {
        this.armorPoints = points;
        return this;
    }

    public int armorPoints() {
        return this.armorPoints;
    }

    /** No vanilla armor attribute: protection is handled per body segment (SegmentArmor). */
    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
            net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        com.google.common.collect.ImmutableMultimap.Builder<net.minecraft.world.entity.ai.attributes.Attribute,
                net.minecraft.world.entity.ai.attributes.AttributeModifier> b = com.google.common.collect.ImmutableMultimap.builder();
        for (java.util.Map.Entry<net.minecraft.world.entity.ai.attributes.Attribute,
                net.minecraft.world.entity.ai.attributes.AttributeModifier> en : super.getDefaultAttributeModifiers(slot).entries()) {
            if (en.getKey() != net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) {
                b.put(en.getKey(), en.getValue());
            }
        }
        return b.build();
    }

    public java.util.Set<WearSlot> blockedSlots() {
        return this.blocked;
    }

    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props) {
        this(material, type, props, "rust_armor");
    }

    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props, String set) {
        this(material, type, props, set, set, null);
    }

    /** set = geo name, texture = texture name, wear = Rust slot (null = by armor type). */
    public RustArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties props, String set, String texture,
            WearSlot wear) {
        super(material, type, props);
        this.set = set;
        this.texture = texture;
        if (wear != null) {
            this.wear = wear;
        } else {
            switch (type) {
                case HELMET: this.wear = WearSlot.HEAD; break;
                case CHESTPLATE: this.wear = WearSlot.CHEST; break;
                case LEGGINGS: this.wear = WearSlot.LEGS; break;
                default: this.wear = WearSlot.FEET; break;
            }
        }
    }

    public WearSlot wearSlot() {
        return this.wear;
    }

    public String geoName() {
        return this.set;
    }

    public String textureName() {
        return this.texture;
    }

    /** Extra Rust slots (face/torso/hands) are not vanilla armor slots: equip them into our own container. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        WearSlot target = WearManager.targetSlot(player, player.getItemInHand(hand));
        if (WearManager.conflict(player, target, player.getItemInHand(hand))) {
            if (!level.isClientSide) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.rustinventory.conflict")
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
            }
            return net.minecraft.world.InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        if (target != null && target.isExtra()) {
            if (!level.isClientSide) {
                WearManager.equipExtra(player, hand, target);
            }
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level,
            java.util.List<net.minecraft.network.chat.Component> tips, net.minecraft.world.item.TooltipFlag flag) {
        tips.add(net.minecraft.network.chat.Component.translatable("gui.rustinventory.slot." + this.wear.id)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        tips.add(net.minecraft.network.chat.Component.translatable("gui.rustinventory.armor_tip", this.armorPoints,
                net.minecraft.network.chat.Component.translatable("gui.rustinventory.seg." + this.wear.segment().id))
                .withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        super.appendHoverText(stack, level, tips, flag);
    }

    /** Vanilla armor layer asks for a texture; point it at our single armor sheet. */
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return RustInventoryMod.MODID + ":textures/armor/" + this.texture + ".png";
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private GeoArmorRenderer<?> renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
                    HumanoidModel<?> original) {
                if (this.renderer == null) {
                    this.renderer = new RustArmorRenderer(RustArmorItem.this.set, RustArmorItem.this.texture);
                }
                this.renderer.prepForRender(entity, stack, slot, original);
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
