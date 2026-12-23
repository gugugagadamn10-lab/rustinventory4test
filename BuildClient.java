package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client side of building. The blue / red preview is drawn only here, on the player's own screen: it is never an
 * entity and never sent over the network, so other players cannot see it.
 */
public final class BuildClient {
    private static final int FULL_BRIGHT = 15728880;
    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "block/white_concrete");

    private BuildClient() {
    }

    /** the current aim (computed once per tick) */
    private static BuildLogic.Target target;
    private static boolean affordable;
    /** hammer / C4: the piece you aim at */
    private static BuildPieceEntity aimed;

    private static final String[] PIECE_DESC = {
            "Каждому дому нужен фундамент. Ставится на землю и рядом с другим фундаментом.",
            "Стена по краю фундамента или перекрытия, можно ставить друг на друга.",
            "Стена с проходом.",
            "Перекрытие: рядом с перекрытием или на верх стены.",
            "U-образная лестница на фундамент или перекрытие: два пролёта и площадка.",
            "Стена с окном.",
            "Стена с широким двойным проходом.",
            "Низкая стенка: на неё можно запрыгнуть, а сверху положить перекрытие."};

    /** called by the server: show the code lock keypad */
    public static void openCode(int entityId, int mode) {
        Minecraft.getInstance().setScreen(new CodeScreen(entityId, mode));
    }

    private static String name(BuildPiece p) {
        return Component.translatableWithFallback(p.langKey(), p.fallback()).getString();
    }

    private static final String[] PIECE_ICON = {"foundation", "wall", "doorway", "floor", "stairs", "window",
            "double_doorway", "half_wall"};

    private static void openPlanWheel(Minecraft mc) {
        List<PlanWheelScreen.Entry> l = new ArrayList<>();
        for (int pi = 0; pi < BuildPiece.PLAN_COUNT; pi++) {
            BuildPiece p = BuildPiece.byPlan(pi);
            l.add(new PlanWheelScreen.Entry(name(p), PIECE_DESC[pi], "Дерево: -" + p.cost, PIECE_ICON[pi]));
        }
        int cur = BuildLogic.selected(mc.player.getMainHandItem()).planIndex();
        mc.setScreen(new PlanWheelScreen(l, cur, i -> {
            BuildSystem.CH.sendToServer(new BuildSystem.Msg(1, i));
            mc.player.getMainHandItem().getOrCreateTag().putInt("Piece", i);
        }));
    }

    /** hammer wheel order -> the mode stored in the hammer */
    private static final int[] HAMMER_MODES = {BuildSystem.ROTATE, BuildSystem.UPGRADE_WOOD, BuildSystem.UPGRADE_STONE,
            BuildSystem.UPGRADE_METAL, BuildSystem.DEMOLISH};

    private static void openHammerWheel(Minecraft mc) {
        List<PlanWheelScreen.Entry> l = new ArrayList<>();
        l.add(new PlanWheelScreen.Entry("Повернуть", "Повернуть или перевернуть блок, чтобы он смотрел в другую сторону.", "",
                "hammer_rotate"));
        l.add(new PlanWheelScreen.Entry("Дерево", "Улучшить солому до дерева. Цена: дерево.", "", "hammer_wood"));
        l.add(new PlanWheelScreen.Entry("Камень", "Улучшить постройку сразу до камня. Цена: булыжник.", "",
                "hammer_stone"));
        l.add(new PlanWheelScreen.Entry("Металл", "Улучшить постройку сразу до металла (из дерева или камня). Цена: железные слитки.",
                "", "hammer_metal"));
        l.add(new PlanWheelScreen.Entry("Снести", "Убрать постройку (только свою).", "", "hammer_demolish"));
        ItemStack h = mc.player.getMainHandItem();
        int mode = h.hasTag() ? h.getTag().getInt("Mode") : 0;
        int cur = 0;
        for (int i = 0; i < HAMMER_MODES.length; i++) {
            if (HAMMER_MODES[i] == mode || (mode == BuildSystem.UPGRADE && i == 2)) {
                cur = i;
            }
        }
        mc.setScreen(new PlanWheelScreen(l, cur, i -> {
            BuildSystem.CH.sendToServer(new BuildSystem.Msg(2, HAMMER_MODES[i]));
            mc.player.getMainHandItem().getOrCreateTag().putInt("Mode", HAMMER_MODES[i]);
        }));
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(BuildSystem.PIECE.get(), BuildPieceRenderer::new);
            e.registerEntityRenderer(BuildSystem.C4.get(), C4Renderer::new);
            e.registerEntityRenderer(BuildSystem.LOOT_BAG.get(), LootBagRenderer::new);
            e.registerEntityRenderer(MolotovSystem.THROWN.get(), MolotovRenderer::new);
            e.registerEntityRenderer(MolotovSystem.FIRE.get(), MolotovFireRenderer::new);
            e.registerEntityRenderer(JunkSystem.BARREL.get(), JunkBarrelRenderer::new);
        }

        @SubscribeEvent
        public static void screens(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e) {
            e.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(BuildSystem.FURNACE_MENU.get(),
                    FurnaceScreen::new));
        }

        @SubscribeEvent
        public static void models(ModelEvent.RegisterAdditional e) {
            e.register(BuildPieceRenderer.WALL_WOOD);
            e.register(BuildPieceRenderer.WALL_STONE);
            e.register(BuildPieceRenderer.FOUNDATION_STONE);
            e.register(BuildPieceRenderer.FLOOR_WOOD);
            e.register(BuildPieceRenderer.FLOOR_STONE);
            e.register(BuildPieceRenderer.FOUNDATION_METAL);
            e.register(BuildPieceRenderer.WALL_METAL);
            e.register(BuildPieceRenderer.FLOOR_METAL);
            e.register(JunkBarrelRenderer.WHITE);
            e.register(JunkBarrelRenderer.BLUE);
            e.register(BuildPieceRenderer.MVK_DOOR);
            e.register(BuildPieceRenderer.MVK_SHELL);
            e.register(BuildPieceRenderer.DOOR);
            e.register(BuildPieceRenderer.WOODEN_DOOR);
            e.register(BuildPieceRenderer.STRAW_FOUNDATION);
            e.register(BuildPieceRenderer.STRAW_WALL);
            e.register(BuildPieceRenderer.STRAW_FLOOR);
            e.register(BuildPieceRenderer.CODE_LOCK);
            e.register(BuildPieceRenderer.CHEST);
            e.register(BuildPieceRenderer.FURNACE);
            e.register(BuildPieceRenderer.SLEEPING_BAG);
            e.register(LootBagRenderer.MODEL);
            e.register(BuildPieceRenderer.LADDER);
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
            aimed = null;
            if (mc.player == null || mc.level == null || mc.screen != null) {
                return;
            }
            ItemStack hand = mc.player.getMainHandItem();
            if (hand.is(BuildSystem.PLAN.get())) {
                BuildPiece piece = BuildLogic.selected(hand);
                affordable = BuildLogic.affordable(mc.player, piece);
                target = BuildLogic.compute(mc.level, mc.player, piece);
            } else if (hand.is(BuildSystem.LADDER_ITEM.get())) {
                affordable = true;
                target = BuildLogic.computeLadder(mc.level, mc.player);
            } else if (hand.is(BuildSystem.CHEST_ITEM.get())) {
                affordable = true;
                target = BuildLogic.computeChest(mc.level, mc.player);
            } else if (hand.is(BuildSystem.FURNACE_ITEM.get())) {
                affordable = true;
                target = BuildLogic.computeFurnace(mc.level, mc.player);
            } else if (hand.is(BuildSystem.BAG_ITEM.get())) {
                affordable = true;
                target = BuildLogic.computeBag(mc.level, mc.player);
            } else if (hand.is(BuildSystem.HAMMER.get()) || BuildSystem.isCharge(hand)) {
                double reach = hand.is(BuildSystem.HAMMER.get()) ? BuildSystem.HAMMER_REACH : BuildSystem.C4_REACH;
                BuildLogic.Hit h = BuildLogic.raycast(mc.level, mc.player, reach);
                aimed = h == null ? null : h.ent;
            }
        }

        /** plan: LMB places, RMB opens the wheel. hammer: LMB applies the mode, RMB opens the wheel. C4: LMB sticks it */
        // HIGHEST + receiveCanceled: JEG cancels the attack key while a gun / grenade is in the hand, and then the C4
        // click never arrived
        @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
        public static void onInput(InputEvent.InteractionKeyMappingTriggered e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                return;
            }
            ItemStack hand = mc.player.getMainHandItem();
            boolean plan = hand.is(BuildSystem.PLAN.get());
            boolean hammer = hand.is(BuildSystem.HAMMER.get());
            boolean c4 = BuildSystem.isCharge(hand);
            if (e.isUseItem() && mc.screen == null
                    && (hand.is(BuildSystem.CHEST_ITEM.get()) || hand.is(BuildSystem.LADDER_ITEM.get())
                            || hand.is(BuildSystem.FURNACE_ITEM.get()) || hand.is(BuildSystem.BAG_ITEM.get()))) {
                e.setCanceled(true);
                e.setSwingHand(false);
                long now = System.currentTimeMillis();
                if (now - lastDoorClick > 350L) {
                    lastDoorClick = now;
                    BuildSystem.CH.sendToServer(new BuildSystem.Msg(hand.is(BuildSystem.LADDER_ITEM.get()) ? 10
                            : (hand.is(BuildSystem.FURNACE_ITEM.get()) ? 11 : (hand.is(BuildSystem.BAG_ITEM.get()) ? 12 : 9)), 0));
                }
                return;
            }
            if (e.isUseItem() && mc.screen == null) {
                BuildLogic.Hit dh = BuildLogic.raycast(mc.level, mc.player, BuildSystem.HAMMER_REACH);
                if (dh != null && dh.ent != null) {
                    boolean doorItem = BuildSystem.isDoorItem(hand);
                    boolean lockItem = hand.is(BuildSystem.CODE_LOCK.get());
                    int op = -1;
                    if (doorItem && dh.ent.kind() == BuildPiece.DOORWAY) {
                        op = 5;
                    } else if (dh.ent.kind().isDoor() && !plan && !hammer && !hand.is(MolotovSystem.MOLOTOV.get())) {
                        op = lockItem && !dh.ent.hasLock() ? 7 : 8;
                    }
                    if (op >= 0) {
                        e.setCanceled(true);
                        e.setSwingHand(false);
                        long now = System.currentTimeMillis();
                        if (now - lastDoorClick > 350L) {
                            lastDoorClick = now;
                            BuildSystem.CH.sendToServer(new BuildSystem.Msg(op, 0));
                        }
                        return;
                    }
                }
            }
            if (!plan && !hammer && !c4) {
                return;
            }
            if (e.isAttack()) {
                if (c4) {
                    BuildLogic.Hit ch = BuildLogic.raycast(mc.level, mc.player, BuildSystem.C4_REACH);
                    if (ch == null || ch.ent == null) {
                        return;
                    }
                }
                e.setCanceled(true);
                e.setSwingHand(false);
                BuildSystem.CH.sendToServer(new BuildSystem.Msg(plan ? 0 : (hammer ? 3 : 4), 0));
            } else if (e.isUseItem() && (plan || hammer)) {
                e.setCanceled(true);
                e.setSwingHand(false);
                if (mc.screen == null) {
                    if (plan) {
                        openPlanWheel(mc);
                    } else {
                        openHammerWheel(mc);
                    }
                }
            }
        }

        private static java.lang.reflect.Method setPos;
        private static long lastDoorClick;

        @SubscribeEvent
        public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
            Camera cam = e.getCamera();
            Minecraft mc = Minecraft.getInstance();
            if (!cam.isDetached() || mc.level == null || cam.getEntity() == null) {
                return;
            }
            Vec3 eye = cam.getEntity().getEyePosition((float) e.getPartialTick());
            Vec3 pos = cam.getPosition();
            Vec3 d = pos.subtract(eye);
            double len = d.length();
            if (len < 1.0E-3D) {
                return;
            }
            double best = -1.0D;
            for (BuildPieceEntity o : mc.level.getEntitiesOfClass(BuildPieceEntity.class,
                    new AABB(eye, pos).inflate(1.0D))) {
                var hit = o.getBoundingBox().clip(eye, pos);
                if (hit.isPresent()) {
                    double t = hit.get().distanceTo(eye);
                    if (best < 0.0D || t < best) {
                        best = t;
                    }
                }
            }
            if (best < 0.0D) {
                return;
            }
            double nt = Math.max(0.0D, best - 0.25D);
            Vec3 np = eye.add(d.scale(nt / len));
            try {
                if (setPos == null) {
                    for (java.lang.reflect.Method m : Camera.class.getDeclaredMethods()) {
                        if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == Vec3.class
                                && m.getReturnType() == void.class) {
                            m.setAccessible(true);
                            setPos = m;
                            break;
                        }
                    }
                }
                if (setPos != null) {
                    setPos.invoke(cam, np);
                }
            } catch (Throwable t) {
                // no camera clipping then
            }
        }

        @SubscribeEvent
        public static void onRender(RenderLevelStageEvent e) {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                    || (target == null && aimed == null)) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = e.getCamera().getPosition();
            PoseStack ps = e.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            ps.pushPose();
            ps.translate(-cam.x, -cam.y, -cam.z);
            if (target != null) {
                boolean ok = target.fits && affordable;
                int r = ok ? 30 : 235;
                int g = ok ? 150 : 40;
                int b = ok ? 255 : 40;
                TextureAtlasSprite white = BuildPieceRenderer.sprite(WHITE);
                // entity-style translucent boxes (same pipeline as the placed pieces) + a line contour
                VertexConsumer fill = buf.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
                for (AABB box : target.boxes) {
                    BuildPieceRenderer.boxQuads(fill, ps.last(), box.inflate(0.004D), white, r, g, b, 120, FULL_BRIGHT);
                }
                buf.endBatch(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
                VertexConsumer lines = buf.getBuffer(RenderType.lines());
                for (AABB box : target.boxes) {
                    LevelRenderer.renderLineBox(ps, lines, box.inflate(0.006D), r / 255.0F, g / 255.0F, b / 255.0F,
                            1.0F);
                }
                buf.endBatch(RenderType.lines());
            }
            if (aimed != null) {
                VertexConsumer lines = buf.getBuffer(RenderType.lines());
                boolean hammer = mc.player != null && mc.player.getMainHandItem().is(BuildSystem.HAMMER.get());
                for (AABB box : BuildLogic.groupBoxes(mc.level, aimed)) {
                    LevelRenderer.renderLineBox(ps, lines, box.inflate(0.006D), hammer ? 1.0F : 0.2F,
                            hammer ? 0.85F : 1.0F, 0.2F, 1.0F);
                }
                buf.endBatch(RenderType.lines());
            }
            ps.popPose();
        }

        /** "OPEN DOOR" prompt under the crosshair (like the Rust one) */
        @SubscribeEvent
        public static void onDoorPrompt(RenderGuiOverlayEvent.Post e) {
            if (e.getOverlay() != VanillaGuiOverlay.CROSSHAIR.type()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) {
                return;
            }
            if (LootBagEntity.aimed(mc.level, mc.player, BuildSystem.DOOR_REACH) != null) {
                drawOpenPrompt(e, mc);
                return;
            }
            BuildLogic.Hit h = BuildLogic.raycast(mc.level, mc.player, BuildSystem.DOOR_REACH);
            if (h != null && h.ent != null
                    && (h.ent.kind() == BuildPiece.CHEST || h.ent.kind() == BuildPiece.FURNACE
                            || h.ent.kind() == BuildPiece.SLEEPING_BAG)) {
                drawOpenPrompt(e, mc);
                return;
            }
            if (h == null || h.ent == null || !h.ent.kind().isDoor()) {
                return;
            }
            BuildPieceEntity d = h.ent;
            var g = e.getGuiGraphics();
            int cx = e.getWindow().getGuiScaledWidth() / 2;
            int cy = e.getWindow().getGuiScaledHeight() / 2;
            // door icon
            int ix = cx - 5;
            int iy = cy + 12;
            g.fill(ix - 1, iy - 1, ix + 11, iy + 17, 0xFFD8D4CC);
            g.fill(ix, iy, ix + 10, iy + 16, 0xFF3B3B3B);
            g.fill(ix + 7, iy + 8, ix + 9, iy + 10, 0xFFD8D4CC);
            String main = (d.isOpen() ? "ЗАКРЫТЬ" : "ОТКРЫТЬ") + " ДВЕРЬ";
            g.drawCenteredString(mc.font, "[" + DoorKeys.KEY.getTranslatedKeyMessage().getString() + "] " + main, cx, iy + 22, 0xFFE6E0D4);
            int ly = iy + 33;
            boolean lockInHand = mc.player.getMainHandItem().is(BuildSystem.CODE_LOCK.get());
            if (lockInHand && !d.hasLock()) {
                g.drawCenteredString(mc.font, "[ПКМ] УСТАНОВИТЬ ЗАМОК", cx, ly, 0xFFB9B4A8);
                ly += 11;
            } else if (d.hasLock()) {
                g.drawCenteredString(mc.font, "[ПКМ] ВВЕСТИ КОД", cx, ly, 0xFFB9B4A8);
                ly += 11;
            }
            if (d.kind() == BuildPiece.MVK_DOOR) {
                g.drawCenteredString(mc.font, "[ПКМ] " + (d.isWindowOpen() ? "ЗАКРЫТЬ" : "ОТКРЫТЬ") + " ОКНО", cx, ly,
                        0xFFB9B4A8);
            }
        }

        /** the Rust-like "open" label of a box: an open-box icon and OPEN above the crosshair, the key under it */
        private static void drawOpenPrompt(RenderGuiOverlayEvent.Post e, Minecraft mc) {
            var g = e.getGuiGraphics();
            int cx = e.getWindow().getGuiScaledWidth() / 2;
            int cy = e.getWindow().getGuiScaledHeight() / 2;
            int white = 0xFFFFFFFF;
            int ix = cx - 7;
            int iy = cy - 36;
            // box body
            g.fill(ix + 1, iy + 6, ix + 13, iy + 7, white);
            g.fill(ix + 1, iy + 13, ix + 13, iy + 14, white);
            g.fill(ix + 1, iy + 6, ix + 2, iy + 14, white);
            g.fill(ix + 12, iy + 6, ix + 13, iy + 14, white);
            g.fill(ix + 6, iy + 6, ix + 8, iy + 9, white);
            // the two open lid flaps
            g.fill(ix - 1, iy + 2, ix + 5, iy + 3, white);
            g.fill(ix - 1, iy + 2, ix, iy + 6, white);
            g.fill(ix + 9, iy + 2, ix + 15, iy + 3, white);
            g.fill(ix + 14, iy + 2, ix + 15, iy + 6, white);
            String word = Component.translatableWithFallback("gui.rustinventory.open", "ОТКРЫТЬ").getString()
                    .toUpperCase();
            g.drawCenteredString(mc.font, word, cx, cy - 19, white);
            g.drawCenteredString(mc.font, "[" + DoorKeys.KEY.getTranslatedKeyMessage().getString() + "]", cx, cy + 10,
                    0xFFB9B4A8);
        }

        @SubscribeEvent
        public static void onHud(RenderGuiOverlayEvent.Post e) {
            if (e.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || (target == null && aimed == null)) {
                return;
            }
            int w = e.getWindow().getGuiScaledWidth();
            int h = e.getWindow().getGuiScaledHeight();
            var g = e.getGuiGraphics();
            int x = w / 2 + 100;
            int y = h - 62;
            if (target != null) {
                BuildPiece piece = target.piece;
                int colour = affordable ? 0xFFFFFFFF : 0xFFFF5555;
                g.drawString(mc.font, name(piece), x, y, 0xFFFFFFFF, true);
                if (piece.cost > 0) {
                    g.drawString(mc.font, "Дерево: -" + piece.cost, x, y + 10, colour, true);
                }
                if (!target.fits) {
                    g.drawString(mc.font, "Мешает блок или постройка", x, y + 20, 0xFFFF5555, true);
                } else if (!affordable) {
                    g.drawString(mc.font, "Не хватает дерева", x, y + 20, 0xFFFF5555, true);
                }
            } else if (aimed != null) {
                // Rust style: percent + HP above the crosshair, thin white bar below
                float max = Math.max(1.0F, aimed.maxHp());
                float hp = Math.max(0.0F, Math.min(aimed.hp(), max));
                int pct = Math.round(hp / max * 100.0F);
                int bw = 100;
                int bx = w / 2 - bw / 2;
                int by = (int) (h * 0.27F) + 8;
                g.pose().pushPose();
                g.pose().translate(bx, by - 9, 0.0F);
                g.pose().scale(0.75F, 0.75F, 1.0F);
                g.drawString(mc.font, pct + "% ПРОЧНОСТЬ", 0, 0, 0xFFFFFFFF, true);
                String hs = (int) Math.ceil(hp) + " / " + (int) max;
                g.drawString(mc.font, hs, (int) (bw / 0.75F) - mc.font.width(hs), 0, 0xFFFFFFFF, true);
                g.pose().popPose();
                g.fill(bx, by, bx + bw, by + 3, 0x66000000);
                g.fill(bx, by, bx + Math.round(bw * hp / max), by + 3, 0xFFFFFFFF);
            }
        }
    }
}
