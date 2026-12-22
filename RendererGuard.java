package com.rustinv;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Safety net (client only). An entity whose type has no renderer crashes the whole game in the render loop
 * (NullPointerException in EntityRenderDispatcher.shouldRender). Such an entity is not added to the client world at all,
 * and the type is written to the log once, so the cause can be found instead of the world becoming unenterable.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class RendererGuard {
    private static final Logger LOG = LogManager.getLogger("RustInventory");
    private static final Set<ResourceLocation> REPORTED = new HashSet<>();

    private RendererGuard() {
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide || e.getEntity() instanceof Player) {
            return;
        }
        Entity en = e.getEntity();
        try {
            if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(en) != null) {
                return;
            }
        } catch (Throwable t) {
            return;
        }
        e.setCanceled(true);
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(en.getType());
        if (REPORTED.add(key)) {
            LOG.error("No entity renderer is registered for {} ({}): the entity is not shown, to avoid a crash", key,
                    en.getClass().getName());
        }
    }
}
