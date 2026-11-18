package com.rustinv;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side of ExplosionFx: particles and the camera shake. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ExplosionFxClient {
    private static final long SHAKE_MS = 1100L;
    private static long shakeStart = 0L;
    private static float shakeStrength = 0.0F;

    private static final java.util.List<double[]> MUTES = new java.util.ArrayList<>();

    private ExplosionFxClient() {
    }

    static void mute(ExplosionFx.Mute m) {
        long now = System.currentTimeMillis();
        MUTES.removeIf(a -> now - (long) a[3] > 4000L);
        MUTES.add(new double[] {m.x(), m.y(), m.z(), now});
    }

    /** the vanilla explosion sound of a rocket is replaced by the custom one (played by the server) */
    @SubscribeEvent
    public static void onSound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
        if (MUTES.isEmpty() || e.getSound() == null
                || !e.getSound().getLocation().equals(new net.minecraft.resources.ResourceLocation("entity.generic.explode"))) {
            return;
        }
        long now = System.currentTimeMillis();
        MUTES.removeIf(a -> now - (long) a[3] > 4000L);
        for (int i = 0; i < MUTES.size(); i++) {
            double[] a = MUTES.get(i);
            double dx = e.getSound().getX() - a[0];
            double dy = e.getSound().getY() - a[1];
            double dz = e.getSound().getZ() - a[2];
            if (dx * dx + dy * dy + dz * dz < 9.0D) {
                MUTES.remove(i);
                e.setSound(null);
                return;
            }
        }
    }

    static void play(ExplosionFx.Msg m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        RandomSource r = mc.level.random;
        float p = m.power();
        if (p >= 0.8F) {
            mc.level.addParticle(ParticleTypes.EXPLOSION_EMITTER, m.x(), m.y(), m.z(), 0.0D, 0.0D, 0.0D);
        } else {
            mc.level.addParticle(ParticleTypes.EXPLOSION, m.x(), m.y(), m.z(), 1.0D, 0.0D, 0.0D);
        }
        int flames = (int) (70 * p);
        for (int i = 0; i < flames; i++) {
            Vec3 d = dir(r).scale(0.12D + r.nextDouble() * 0.45D * p);
            mc.level.addParticle(ParticleTypes.FLAME, m.x(), m.y(), m.z(), d.x, d.y * 0.8D + 0.05D, d.z);
        }
        for (int i = 0; i < (int) (18 * p); i++) {
            Vec3 d = dir(r).scale(0.1D + r.nextDouble() * 0.3D * p);
            mc.level.addParticle(ParticleTypes.LAVA, m.x(), m.y(), m.z(), d.x, d.y, d.z);
        }
        for (int i = 0; i < (int) (26 * p); i++) {
            Vec3 d = dir(r).scale(0.05D + r.nextDouble() * 0.22D * p);
            mc.level.addParticle(ParticleTypes.LARGE_SMOKE, m.x(), m.y(), m.z(), d.x, d.y + 0.04D, d.z);
        }
        for (int i = 0; i < (int) (14 * p); i++) {
            Vec3 d = dir(r).scale(0.08D + r.nextDouble() * 0.25D * p);
            mc.level.addParticle(ParticleTypes.CLOUD, m.x(), m.y(), m.z(), d.x, d.y + 0.03D, d.z);
        }
        // shake: stronger the closer you are
        double dist = mc.player.position().distanceTo(new Vec3(m.x(), m.y(), m.z()));
        float s = (float) Math.max(0.0D, 1.0D - dist / 40.0D) * p;
        if (s > shakeStrength * shakeLeft()) {
            shakeStrength = s;
            shakeStart = System.currentTimeMillis();
        }
    }

    private static Vec3 dir(RandomSource r) {
        Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
        return v.lengthSqr() < 1.0E-4D ? new Vec3(0, 1, 0) : v.normalize();
    }

    private static float shakeLeft() {
        float t = (System.currentTimeMillis() - shakeStart) / (float) SHAKE_MS;
        return t >= 1.0F ? 0.0F : (1.0F - t) * (1.0F - t);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        float k = shakeStrength * shakeLeft();
        if (k <= 0.001F) {
            return;
        }
        double t = (System.currentTimeMillis() - shakeStart) / 1000.0D;
        e.setPitch(e.getPitch() + (float) (Math.sin(t * 61.0D) * 4.0D * k));
        e.setYaw(e.getYaw() + (float) (Math.sin(t * 47.0D + 1.3D) * 4.0D * k));
        e.setRoll(e.getRoll() + (float) (Math.sin(t * 53.0D + 2.1D) * 5.0D * k));
    }
}
