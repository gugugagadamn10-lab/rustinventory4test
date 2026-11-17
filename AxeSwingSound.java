package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client: the swing sound of the stone axe (the others hear it through the server). */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AxeSwingSound {
    private static int lastTick = -100;

    private AxeSwingSound() {
    }

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (!e.isAttack() || mc.player == null || mc.level == null || !mc.player.getMainHandItem().is(Items.STONE_AXE)
                || mc.player.tickCount - lastTick < 8) {
            return;
        }
        lastTick = mc.player.tickCount;
        mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), TreeSystem.AXE_SWING.get(),
                SoundSource.PLAYERS, 1.0F, 0.95F + mc.level.random.nextFloat() * 0.1F, false);
        ExplosionFx.CH.sendToServer(new ExplosionFx.Swing());
    }
}
