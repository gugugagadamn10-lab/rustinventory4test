package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.MOD)
public final class CraftNet {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "craft"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private CraftNet() {
    }

    // The class is loaded while the mod is constructed (EventBusSubscriber scan), so the channel and the messages
    // are registered in time even if nobody calls init().
    static {
        registerMessages();
    }

    public static void init() {
        // no-op: see static initializer
    }

    private static void registerMessages() {
        CHANNEL.registerMessage(0, QueuePkt.class, QueuePkt::encode, QueuePkt::decode, QueuePkt::handle);
        CHANNEL.registerMessage(1, CancelPkt.class, CancelPkt::encode, CancelPkt::decode, CancelPkt::handle);
        CHANNEL.registerMessage(2, SyncPkt.class, SyncPkt::encode, SyncPkt::decode, SyncPkt::handle);
    }

    public static void queue(String id, int qty) {
        CHANNEL.sendToServer(new QueuePkt(id, qty));
    }

    public static void cancel(int index) {
        CHANNEL.sendToServer(new CancelPkt(index));
    }

    public record QueuePkt(String id, int qty) {
        static void encode(QueuePkt p, FriendlyByteBuf b) {
            b.writeUtf(p.id);
            b.writeVarInt(p.qty);
        }

        static QueuePkt decode(FriendlyByteBuf b) {
            return new QueuePkt(b.readUtf(), b.readVarInt());
        }

        static void handle(QueuePkt p, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer sp = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sp != null) {
                    CraftServer.queue(sp, p.id, p.qty);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record CancelPkt(int index) {
        static void encode(CancelPkt p, FriendlyByteBuf b) {
            b.writeVarInt(p.index);
        }

        static CancelPkt decode(FriendlyByteBuf b) {
            return new CancelPkt(b.readVarInt());
        }

        static void handle(CancelPkt p, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer sp = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sp != null) {
                    CraftServer.cancel(sp, p.index);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record SyncPkt(List<String> ids, int headLeft) {
        static void encode(SyncPkt p, FriendlyByteBuf b) {
            b.writeVarInt(p.ids.size());
            for (String s : p.ids) {
                b.writeUtf(s);
            }
            b.writeVarInt(p.headLeft);
        }

        static SyncPkt decode(FriendlyByteBuf b) {
            int n = b.readVarInt();
            List<String> l = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                l.add(b.readUtf());
            }
            return new SyncPkt(l, b.readVarInt());
        }

        static void handle(SyncPkt p, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> ClientCraft.set(p.ids, p.headLeft));
            ctx.get().setPacketHandled(true);
        }
    }
}
