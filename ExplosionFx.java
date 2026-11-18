package com.rustinv;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Explosion effect for everybody nearby: a fireball with smoke and sparks on the clients plus a camera shake. */
public final class ExplosionFx {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "explosion_fx"), () -> PROTOCOL, PROTOCOL::equals,
            PROTOCOL::equals);
    private static final double RANGE = 64.0D;

    public record Msg(double x, double y, double z, float power) {
    }

    /** client to server: the player swings a stone axe (the others hear it) */
    public record Swing() {
    }

    /** server to client: the next vanilla explosion sound near this point is replaced by a custom one */
    public record Mute(double x, double y, double z) {
    }

    private ExplosionFx() {
    }

    public static void init() {
        CH.registerMessage(0, Msg.class, (m, b) -> {
            b.writeDouble(m.x());
            b.writeDouble(m.y());
            b.writeDouble(m.z());
            b.writeFloat(m.power());
        }, b -> new Msg(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> ExplosionFxClient.play(m)));
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(2, Mute.class, (m, b) -> {
            b.writeDouble(m.x());
            b.writeDouble(m.y());
            b.writeDouble(m.z());
        }, b -> new Mute(b.readDouble(), b.readDouble(), b.readDouble()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> ExplosionFxClient.mute(m)));
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(1, Swing.class, (m, b) -> {
        }, b -> new Swing(), (m, ctx) -> {
            net.minecraft.server.level.ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null && p.getMainHandItem().is(net.minecraft.world.item.Items.STONE_AXE)) {
                    p.level().playSound(p, p.getX(), p.getY(), p.getZ(), TreeSystem.AXE_SWING.get(),
                            net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.95F + p.getRandom().nextFloat() * 0.1F);
                }
            });
            ctx.get().setPacketHandled(true);
        });
    }

    /** a JEG rocket explodes: custom sound for everybody nearby, the vanilla one is muted */
    public static void rocketSound(net.minecraft.world.level.Level level, double x, double y, double z) {
        if (level instanceof ServerLevel sl) {
            CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, RANGE,
                    sl.dimension())), new Mute(x, y, z));
            level.playSound(null, x, y, z, TreeSystem.ROCKET_BOOM.get(), net.minecraft.sounds.SoundSource.BLOCKS, 5.0F,
                    1.0F);
        }
    }

    /** power: 1 = C4 / rocket, less = smaller */
    public static void boom(net.minecraft.world.level.Level level, double x, double y, double z, float power) {
        if (level instanceof ServerLevel sl) {
            CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, RANGE,
                    sl.dimension())), new Msg(x, y, z, power));
        }
    }
}
