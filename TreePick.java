package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client: the trees are real blocks. A left click on a block of a tree does not start mining it: the hit goes to the
 * server as a chop (the server decides by a ray against the exact shapes of the tree).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TreePick {
    private TreePick() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gameMode == null || mc.screen != null) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult bh) || bh.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = bh.getBlockPos();
        TreeEntity t = TreeSystem.treeAt(mc.level, pos);
        if (t == null || (mc.player.isCreative() && mc.player.hasPermissions(2))) {
            return;
        }
        if (t.ownsSolid(pos)) {
            TreeSystem.CH.sendToServer(new TreeSystem.Hit(t.getId()));
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
        e.setCanceled(true);
    }
}
