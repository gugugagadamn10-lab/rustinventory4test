package com.rustinv;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;

/** Rust-style loot crate: 5 slots of random loot, disappears when looted, respawns after 5 minutes. */
public class LootCrateBlock extends Block implements EntityBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final VoxelShape FULL = Block.box(0, 0, 0, 16, 16, 16);

    public LootCrateBlock() {
        super(BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable().noOcclusion()
                .sound(SoundType.METAL).pushReaction(PushReaction.BLOCK).isValidSpawn((s, g, p, e) -> false));
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(ACTIVE);
    }

    protected VoxelShape activeShape() {
        return FULL;
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) {
        return s.getValue(ACTIVE) ? activeShape() : Shapes.empty();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) {
        return s.getValue(ACTIVE) ? activeShape() : Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState s, BlockGetter g, BlockPos p) {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LootCrateBE(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return (l, p, s, be) -> {
            if (be instanceof LootCrateBE c) c.serverTick();
        };
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand h, BlockHitResult r) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        open(level, pos, p);
        return InteractionResult.CONSUME;
    }

    /** Server side: open the loot menu. */
    public static void open(Level level, BlockPos pos, Player p) {
        if (level.isClientSide || !(p instanceof ServerPlayer sp)) return;
        if (level.getBlockEntity(pos) instanceof LootCrateBE be && level.getBlockState(pos).getValue(ACTIVE)) {
            NetworkHooks.openScreen(sp, new SimpleMenuProvider((id, inv, pl) -> new CrateMenu(id, inv, be.inv, be),
                    level.getBlockState(pos).getBlock().getName()), buf -> buf.writeBlockPos(pos));
        }
    }
}
