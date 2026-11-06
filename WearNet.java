package com.rustinv;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class WearNet {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "wear"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private WearNet() {
    }

    public static void init() {
        CHANNEL.registerMessage(0, SyncPacket.class, SyncPacket::encode, SyncPacket::decode, SyncPacket::handle);
    }

    public static class SyncPacket {
        final int entityId;
        final ItemStack[] stacks;

        public SyncPacket(int entityId, ItemStack[] stacks) {
            this.entityId = entityId;
            this.stacks = stacks;
        }

        static void encode(SyncPacket p, FriendlyByteBuf buf) {
            buf.writeVarInt(p.entityId);
            for (int i = 0; i < WearSlot.EXTRA_COUNT; i++) {
                buf.writeItem(p.stacks[i]);
            }
        }

        static SyncPacket decode(FriendlyByteBuf buf) {
            int id = buf.readVarInt();
            ItemStack[] st = new ItemStack[WearSlot.EXTRA_COUNT];
            for (int i = 0; i < st.length; i++) {
                st[i] = buf.readItem();
            }
            return new SyncPacket(id, st);
        }

        static void handle(SyncPacket p, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> ClientWear.set(p.entityId, p.stacks));
            ctx.get().setPacketHandled(true);
        }
    }
}
