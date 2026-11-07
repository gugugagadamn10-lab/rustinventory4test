package com.rustinv;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class BoatNet {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "boat"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private BoatNet() {
    }

    public static void init() {
        CHANNEL.registerMessage(0, Use.class, Use::encode, Use::decode, Use::handle);
        CHANNEL.registerMessage(1, Cloth.class, Cloth::encode, Cloth::decode, Cloth::handle);
    }

    /** Client pressed the interact key (E) while looking at a boat. */
    public static class Use {
        final int id;

        public Use(int id) {
            this.id = id;
        }

        static void encode(Use m, FriendlyByteBuf b) {
            b.writeVarInt(m.id);
        }

        static Use decode(FriendlyByteBuf b) {
            return new Use(b.readVarInt());
        }

        static void handle(Use m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sp = c.getSender();
                if (sp == null || !sp.isAlive() || sp.isSpectator()) return;
                Entity e = sp.level().getEntity(m.id);
                if (e instanceof RustBoat b && sp.distanceTo(b) < 7.0F) b.use(sp);
            });
            c.setPacketHandled(true);
        }
    }

    /** Client pressed E while looking at a cloth bush. */
    public static class Cloth {
        final net.minecraft.core.BlockPos pos;

        public Cloth(net.minecraft.core.BlockPos pos) {
            this.pos = pos;
        }

        static void encode(Cloth m, FriendlyByteBuf b) {
            b.writeBlockPos(m.pos);
        }

        static Cloth decode(FriendlyByteBuf b) {
            return new Cloth(b.readBlockPos());
        }

        static void handle(Cloth m, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sp = c.getSender();
                if (sp == null || !sp.isAlive() || sp.isSpectator()) return;
                if (sp.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 49) return;
                var blk = sp.level().getBlockState(m.pos).getBlock();
                if (blk instanceof ClothBushBlock) ClothBushBlock.harvest(sp.level(), m.pos, sp);
                else if (blk instanceof LootCrateBlock) LootCrateBlock.open(sp.level(), m.pos, sp);
            });
            c.setPacketHandled(true);
        }
    }
}
