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
}
