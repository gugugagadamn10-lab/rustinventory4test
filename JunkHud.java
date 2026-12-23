package com.rustinv;

import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The white health bar of a barrel under the crosshair, drawn like the bar of the Rust screenshot: the name on the left,
 * "hp / max" on the right, under them a white bar on an olive background in a thin light frame. Everything is
 * measured on that 1080p screenshot and scaled with the height of the window.
 */
public final class JunkHud {
    private static final double REACH = 6.0D;

    private JunkHud() {
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    // the names are unique on purpose: Forge generates the handler class of an event method from the simple name of the
    // class, the method and the event, so a second "Register.onRegister(RegisterGuiOverlaysEvent)" (RustHud has one)
    // is taken for the first one, which then runs twice ("Overlay already registered") and this one never runs
    public static final class JunkHudEvents {
        @SubscribeEvent
        public static void registerJunkOverlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("junk_hp", (gui, g, partial, w, h) -> render(g));
        }
    }

    private static JunkBarrelEntity aimed(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(1.0F);
        Vec3 end = eye.add(mc.player.getViewVector(1.0F).scale(REACH));
        JunkBarrelEntity best = null;
        double bd = Double.MAX_VALUE;
        for (JunkBarrelEntity b : mc.level.getEntitiesOfClass(JunkBarrelEntity.class,
                new AABB(eye, end).inflate(1.0D))) {
            Optional<Vec3> hit = b.getBoundingBox().clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < bd) {
                    bd = d;
                    best = b;
                }
            }
        }
        if (best == null) {
            return null;
        }
        // a block between the player and the barrel hides it
        BlockHitResult br = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, mc.player));
        if (br.getType() == HitResult.Type.BLOCK && eye.distanceToSqr(br.getLocation()) < bd - 0.01D) {
            return null;
        }
        return best;
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        JunkBarrelEntity b = aimed(mc);
        if (b == null) {
            return;
        }
        int hp = Math.max(0, Math.min(b.hp(), JunkBarrelEntity.MAX_HP));
        double gs = mc.getWindow().getGuiScale();
        int pw = mc.getWindow().getWidth();
        int ph = mc.getWindow().getHeight();
        float f = ph / 1080.0F;
        int barW = Math.round(222.0F * f);
        int barH = Math.max(3, Math.round(11.0F * f));
        int x = pw / 2 - barW / 2;
        int y = Math.round(242.0F * f);
        int fill = Math.round(barW * (float) hp / JunkBarrelEntity.MAX_HP);
        float ts = Math.max(1.0F, 1.6F * f);

        g.pose().pushPose();
        // below: pixels of the window, not the units of the gui
        g.pose().scale((float) (1.0D / gs), (float) (1.0D / gs), 1.0F);
        g.fill(x - 1, y - 1, x + barW + 1, y + barH + 1, 0xFFD0CBC8);
        g.fill(x, y, x + barW, y + barH, 0xF07B8A44);
        g.fill(x, y, x + fill, y + barH, 0xFFFFFFFF);

        String right = hp + " / " + JunkBarrelEntity.MAX_HP;
        int ty = y - Math.round(19.0F * f);
        g.pose().pushPose();
        g.pose().translate(x, ty, 0.0F);
        g.pose().scale(ts, ts, 1.0F);
        g.drawString(mc.font, "БОЧКА", 0, 0, 0xFFFFFFFF, true);
        g.drawString(mc.font, right, (int) (barW / ts) - mc.font.width(right), 0, 0xFFFFFFFF, true);
        g.pose().popPose();
        g.pose().popPose();
    }
}
