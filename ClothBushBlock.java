package com.rustinv;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fml.ModList;

/** Cloth bush: no collision, picked with E (pickupkey) and gives wheat named "Ткань". */
public class ClothBushBlock extends BushBlock {
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

    public ClothBushBlock() {
        super(BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.GRASS)
                .offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    public static ItemStack clothStack(int count) {
        ItemStack cloth = new ItemStack(Items.WHEAT, count);
        cloth.setHoverName(Component.literal("Ткань").withStyle(st -> st.withItalic(false)));
        return cloth;
    }

    /** Server side: remove the bush and give the cloth. */
    public static void harvest(Level level, BlockPos pos, Player player) {
        if (level.isClientSide) return;
        level.removeBlock(pos, false);
        ItemStack cloth = new ItemStack(Items.WHEAT, 10);
        cloth.setHoverName(Component.literal("Ткань").withStyle(st -> st.withItalic(false)));
        if (!player.getInventory().add(cloth)) player.drop(cloth, false);
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand h, BlockHitResult r) {
        if (ModList.get().isLoaded("pickupkey")) return InteractionResult.PASS;
        harvest(level, pos, p);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
