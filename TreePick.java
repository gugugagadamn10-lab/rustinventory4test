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
        if (mc.player.isCreative() && mc.player.hasPermissions(2)) {
            return;
        }
        TreeSystem.ToolStat st = TreeSystem.toolOf(mc.player.getMainHandItem());
        TreeEntity t = TreeSystem.treeAt(mc.level, pos);
        if (t == null) {
            // an old tree (placed before the mod): a tool chops it
            if (st != null && TreeSystem.looksNatural(mc.level, pos)) {
                e.setCanceled(true);
                if (!TreeSystem.onCooldown(mc.player, st)) {
                    TreeSystem.CH.sendToServer(new TreeSystem.HitBlock(pos));
                    mc.player.swing(InteractionHand.MAIN_HAND);
                }
            }
            return;
        }
        e.setCanceled(true);
        if (st == null || TreeSystem.onCooldown(mc.player, st)) {
            return;
        }
        if (t.ownsSolid(pos)) {
            TreeSystem.CH.sendToServer(new TreeSystem.Hit(t.getId()));
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    /** the chainsaw has no cooldown: while the button is held it keeps cutting (every 3 ticks) */
    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent ev) {
        Minecraft mc = Minecraft.getInstance();
        if (ev.phase != net.minecraftforge.event.TickEvent.Phase.END || mc.level == null || mc.player == null
                || mc.screen != null || !mc.options.keyAttack.isDown() || mc.player.tickCount % 3 != 0) {
            return;
        }
        TreeSystem.ToolStat st = TreeSystem.toolOf(mc.player.getMainHandItem());
        if (st == null || st.cooldown() > 0 || !(mc.hitResult instanceof BlockHitResult bh)
                || bh.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = bh.getBlockPos();
        TreeEntity t = TreeSystem.treeAt(mc.level, pos);
        if (t != null) {
            if (t.ownsSolid(pos)) {
                TreeSystem.CH.sendToServer(new TreeSystem.Hit(t.getId()));
            }
        } else if (TreeSystem.looksNatural(mc.level, pos)) {
            TreeSystem.CH.sendToServer(new TreeSystem.HitBlock(pos));
        } else {
            return;
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
    }
}
