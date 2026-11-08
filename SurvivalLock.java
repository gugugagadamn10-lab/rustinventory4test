package com.rustinv;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Survival: blocks cannot be broken and trapdoors cannot be opened. Creative is unaffected. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SurvivalLock {
    private SurvivalLock() {
    }

    private static boolean locked(Player p) {
        return p != null && !p.isCreative() && !p.isSpectator();
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (locked(e.getPlayer())) {
            e.setCanceled(true);
        }
    }

    /** Also stops the cracking animation / progress on the client. */
    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock e) {
        if (locked(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
        if (!locked(e.getEntity())) {
            return;
        }
        BlockState st = e.getLevel().getBlockState(e.getPos());
        if (st.getBlock() instanceof TrapDoorBlock || st.is(BlockTags.TRAPDOORS)) {
            e.setUseBlock(Event.Result.DENY);
        }
    }
}
