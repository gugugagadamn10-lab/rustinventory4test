package com.rustinv;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Sends the radiation level of a player to his client (for the HUD banner and the inventory). */
public final class RadNet {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "radiation"), () -> PROTOCOL, PROTOCOL::equals,
            PROTOCOL::equals);

    public record LevelMsg(int level) {
    }

    /** client side: the level the server told us */
    private static volatile int clientLevel = 0;
    /** server side: last value sent per player */
    private static final Map<UUID, Integer> SENT = new HashMap<>();

    private RadNet() {
    }

    public static int clientLevel() {
        return clientLevel;
    }

    public static void init() {
        CH.registerMessage(0, LevelMsg.class, (m, b) -> b.writeVarInt(m.level()), b -> new LevelMsg(b.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> clientLevel = m.level());
                    ctx.get().setPacketHandled(true);
                });
    }

    /** send when it changed */
    public static void sync(ServerPlayer p, int level) {
        Integer last = SENT.get(p.getUUID());
        if (last == null ? level == 0 : last == level) {
            return;
        }
        SENT.put(p.getUUID(), level);
        CH.send(PacketDistributor.PLAYER.with(() -> p), new LevelMsg(level));
    }

    public static void forget(ServerPlayer p) {
        SENT.remove(p.getUUID());
    }
}
