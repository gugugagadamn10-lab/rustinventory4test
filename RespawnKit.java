package com.rustinv;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** After a respawn: a random one of the spawn points, and the starter kit (pickaxe "Камень" and a torch). */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RespawnKit {
    /** x, y, z of the respawn points */
    private static final double[][] POINTS = {
            {-447.11D, 71.00D, -152.90D},
            {-410.43D, 70.00D, -66.95D},
            {-388.65D, 69.00D, 121.22D},
            {-357.77D, 71.00D, 290.22D},
    };

    private RespawnKit() {
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.isEndConquered() || !(e.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        if (BagNet.respawnAtBag(p)) {
            return; // a sleeping bag was chosen: no random spawn, no starter kit
        }
        double[] pt = POINTS[p.getRandom().nextInt(POINTS.length)];
        p.teleportTo(pt[0], pt[1], pt[2]);
        p.fallDistance = 0.0F;

        ItemStack pick = new ItemStack(Items.WOODEN_PICKAXE);
        pick.setHoverName(Component.literal("Камень"));
        give(p, pick);
        give(p, new ItemStack(Items.TORCH));
    }

    private static void give(ServerPlayer p, ItemStack st) {
        if (!p.getInventory().add(st)) {
            p.drop(st, false);
        }
    }
}
