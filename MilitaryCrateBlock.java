package com.rustinv;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Military crate: same behaviour as the loot crate, different loot and a 7 minute respawn. */
public class MilitaryCrateBlock extends LootCrateBlock {
    private static final VoxelShape SHAPE = Block.box(3.5, 0, 0, 16, 6, 16);

    @Override
    protected VoxelShape activeShape() {
        return SHAPE;
    }
}
