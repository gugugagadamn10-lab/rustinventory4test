package com.rustinv;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Elite crate: same behaviour as the loot crate, better loot and a 10 minute respawn. */
public class EliteCrateBlock extends LootCrateBlock {
    private static final VoxelShape SHAPE = Block.box(6.9, 0, 0, 16, 11.5, 16);

    @Override
    protected VoxelShape activeShape() {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LootCrateBE(EliteCrate.BE.get(), pos, state);
    }
}
