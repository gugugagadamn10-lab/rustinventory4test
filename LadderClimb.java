package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Wall ladders. A player in the air who touches the grab zone in front of a ladder sticks to it: no gravity, no
 * walking. Every jump throws him the way he looks (looking up he flies up, looking away he jumps off); sneaking slides
 * down. The movement itself is the client's (as for any player), the server only clears the fall distance.
 */
public final class LadderClimb {
    /** speed of a ladder jump, along the look direction (blocks per tick) */
    public static final double JUMP_POWER = 0.6D;
    /** after a jump the ladder lets go for this many ticks */
    public static final int RELEASE_TICKS = 6;
    public static final double SLIDE_SPEED = 0.18D;
    /** how far in front of the ladder it grabs and how much to the sides */
    private static final double GRAB_FRONT = 0.4D;
    private static final double GRAB_SIDE = 0.3D;

    private LadderClimb() {
    }

    /** the ladder whose grab zone the player is in, null: none */
    public static BuildPieceEntity zone(Player p) {
        AABB pb = p.getBoundingBox();
        for (BuildPieceEntity e : p.level().getEntitiesOfClass(BuildPieceEntity.class, pb.inflate(1.5D))) {
            if (e.kind() != BuildPiece.LADDER) {
                continue;
            }
            AABB b = e.getBoundingBox();
            int[] n = BuildLogic.facing(e.rot());
            // open side only: it must not reach through the wall behind
            double x0 = b.minX - (n[0] < 0 ? GRAB_FRONT : (n[0] > 0 ? 0.0D : GRAB_SIDE));
            double x1 = b.maxX + (n[0] > 0 ? GRAB_FRONT : (n[0] < 0 ? 0.0D : GRAB_SIDE));
            double z0 = b.minZ - (n[1] < 0 ? GRAB_FRONT : (n[1] > 0 ? 0.0D : GRAB_SIDE));
            double z1 = b.maxZ + (n[1] > 0 ? GRAB_FRONT : (n[1] < 0 ? 0.0D : GRAB_SIDE));
            if (new AABB(x0, b.minY, z0, x1, b.maxY, z1).intersects(pb)) {
                return e;
            }
        }
        return null;
    }

    /** common: no fall damage for someone hanging on a ladder */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Common {
        @SubscribeEvent
        public static void onTick(TickEvent.PlayerTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.player.level().isClientSide) {
                return;
            }
            Player p = e.player;
            if (!p.onGround() && !p.isSpectator() && zone(p) != null) {
                p.fallDistance = 0.0F;
            }
        }
    }

    /** the local player's movement */
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Client {
        private static int release;
        private static boolean prevJump;
        private static boolean stuck;
        private static boolean launch;
        private static boolean slide;

        /** the keys, while stuck: no walking, the jump is the ladder jump, sneak slides down */
        @SubscribeEvent
        public static void onInput(MovementInputUpdateEvent e) {
            Player p = e.getEntity();
            Minecraft mc = Minecraft.getInstance();
            if (p != mc.player) {
                return;
            }
            var in = e.getInput();
            boolean jump = in.jumping;
            boolean edge = jump && !prevJump;
            prevJump = jump;
            stuck = false;
            if (release > 0 || p.onGround() || p.isSpectator() || p.getAbilities().flying || p.isPassenger()
                    || p.isInWater() || p.isInLava() || zone(p) == null) {
                return;
            }
            stuck = true;
            launch = edge;
            slide = in.shiftKeyDown;
            in.forwardImpulse = 0.0F;
            in.leftImpulse = 0.0F;
            in.up = false;
            in.down = false;
            in.left = false;
            in.right = false;
            in.jumping = false;
        }

        /** after the tick's movement: hold still / slide / throw */
        @SubscribeEvent
        public static void onTick(TickEvent.PlayerTickEvent e) {
            if (e.phase != TickEvent.Phase.END || !e.side.isClient() || e.player != Minecraft.getInstance().player) {
                return;
            }
            Player p = e.player;
            if (release > 0) {
                release--;
            }
            if (!stuck) {
                return;
            }
            stuck = false;
            p.fallDistance = 0.0F;
            if (launch) {
                launch = false;
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.scale(JUMP_POWER));
                release = RELEASE_TICKS;
            } else if (slide) {
                p.setDeltaMovement(0.0D, -SLIDE_SPEED, 0.0D);
            } else {
                p.setDeltaMovement(Vec3.ZERO);
            }
        }
    }
}
