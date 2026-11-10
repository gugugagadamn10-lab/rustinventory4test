package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Client side of the building plan. The blue / red preview is drawn only here, on the player's own screen:
 * it is never an entity and never sent over the network, so other players cannot see it.
 */
public final class BuildClient {
    private BuildClient() {
    }

    /** the current aim (computed once per tick) */
    private static BuildLogic.Target target;
    private static boolean affordable;

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(BuildSystem.PIECE.get(), BuildPieceRenderer::new);
        }
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            target = null;
            if (mc.player == null || mc.level == null || mc.screen != null) {
                return;
            }
            ItemStack plan = mc.player.getMainHandItem();
            if (!plan.is(BuildSystem.PLAN.get())) {
                return;
            }
            BuildPiece piece = BuildLogic.selected(plan);
            affordable = BuildLogic.affordable(mc.player, piece);
            target = BuildLogic.compute(mc.level, mc.player, piece);
        }

        /** plan in hand: left click places, right click opens the wheel */
        @SubscribeEvent
        public static void onInput(InputEvent.InteractionKeyMappingTriggered e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !mc.player.getMainHandItem().is(BuildSystem.PLAN.get())) {
                return;
            }
            if (e.isAttack()) {
                e.setCanceled(true);
                e.setSwingHand(false);
                BuildSystem.CH.sendToServer(new BuildSystem.Msg(0, 0));
            } else if (e.isUseItem()) {
                e.setCanceled(true);
                e.setSwingHand(false);
                if (mc.screen == null) {
                    mc.setScreen(new BuildWheelScreen());
                }
            }
        }

        @SubscribeEvent
        public static void onRender(RenderLevelStageEvent e) {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || target == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = e.getCamera().getPosition();
            PoseStack ps = e.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            VertexConsumer vc = buf.getBuffer(RenderType.debugFilledBox());
            boolean ok = target.fits && affordable;
            float r = ok ? 0.10F : 0.90F;
            float g = ok ? 0.70F : 0.10F;
            float b = ok ? 0.95F : 0.10F;
            ps.pushPose();
            ps.translate(-cam.x, -cam.y, -cam.z);
            Matrix4f m = ps.last().pose();
            for (AABB box : target.boxes) {
                filledBox(vc, m, box, r, g, b, 0.55F);
            }
            ps.popPose();
            buf.endBatch(RenderType.debugFilledBox());
        }

        @SubscribeEvent
        public static void onHud(RenderGuiOverlayEvent.Post e) {
            if (e.getOverlay() != VanillaGuiOverlay.HOTBAR.type() || target == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            int w = e.getWindow().getGuiScaledWidth();
            int h = e.getWindow().getGuiScaledHeight();
            BuildPiece piece = target.piece;
            int have = BuildLogic.free(mc.player) ? Integer.MAX_VALUE : BuildLogic.wood(mc.player);
            int colour = affordable ? 0xFFFFFFFF : 0xFFFF5555;
            Component line = Component.translatableWithFallback("build.rustinventory.cost", "Дерево: -%s",
                    piece.cost);
            var g = e.getGuiGraphics();
            int x = w / 2 + 100;
            int y = h - 62;
            g.drawString(mc.font, Component.translatableWithFallback(piece.langKey(), piece.fallback()), x, y,
                    0xFFFFFFFF, true);
            g.drawString(mc.font, line, x, y + 10, colour, true);
            if (!target.fits) {
                g.drawString(mc.font, Component.translatableWithFallback("build.rustinventory.blocked",
                        "Мешает блок или постройка"), x, y + 20, 0xFFFF5555, true);
            } else if (have != Integer.MAX_VALUE && have < piece.cost) {
                g.drawString(mc.font, Component.translatableWithFallback("build.rustinventory.no_wood",
                        "Не хватает дерева"), x, y + 20, 0xFFFF5555, true);
            }
        }
    }

    // ------------------------------------------------------------------------------------------ drawing

    private static void quad(VertexConsumer vc, Matrix4f m, float r, float g, float b, float a, float x0, float y0,
            float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
    }

    static void filledBox(VertexConsumer vc, Matrix4f m, AABB bb, float r, float g, float b, float a) {
        float x0 = (float) bb.minX;
        float y0 = (float) bb.minY;
        float z0 = (float) bb.minZ;
        float x1 = (float) bb.maxX;
        float y1 = (float) bb.maxY;
        float z1 = (float) bb.maxZ;
        quad(vc, m, r, g, b, a, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1); // down
        quad(vc, m, r, g, b, a, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0); // up
        quad(vc, m, r, g, b, a, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0); // north
        quad(vc, m, r, g, b, a, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1); // south
        quad(vc, m, r, g, b, a, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0); // west
        quad(vc, m, r, g, b, a, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1); // east
    }
}
