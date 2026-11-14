package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Sleeping bags: the list sent to the death screen, the choice of a bag, renaming. The respawn itself is done in
 * RespawnKit (it asks respawnAtBag).
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BagNet {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "bags"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** one bag in the list of the death screen; cd = ticks left on the respawn cooldown */
    public record Entry(long id, String name, int cd) {
    }

    /** server to client: the bags of the player who just died */
    public record ListMsg(List<Entry> list) {
    }

    /** client to server: the bag to respawn at (0: the normal random respawn) */
    public record ChooseMsg(long id) {
    }

    /** server to client: open the rename screen */
    public record OpenRenameMsg(int entityId, String name) {
    }

    /** client to server: the new name */
    public record RenameMsg(int entityId, String name) {
    }

    /** player -> the bag he picked on the death screen */
    private static final Map<UUID, Long> CHOSEN = new ConcurrentHashMap<>();

    private BagNet() {
    }

    public static void init() {
        CH.registerMessage(0, ListMsg.class, (m, b) -> {
            b.writeVarInt(m.list().size());
            for (Entry e : m.list()) {
                b.writeLong(e.id());
                b.writeUtf(e.name(), 64);
                b.writeVarInt(e.cd());
            }
        }, b -> {
            int n = b.readVarInt();
            List<Entry> l = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                l.add(new Entry(b.readLong(), b.readUtf(64), b.readVarInt()));
            }
            return new ListMsg(l);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BagClient.setList(m.list())));
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(1, ChooseMsg.class, (m, b) -> b.writeLong(m.id()), b -> new ChooseMsg(b.readLong()),
                (m, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    ctx.get().enqueueWork(() -> {
                        if (p != null) {
                            if (m.id() == 0L) {
                                CHOSEN.remove(p.getUUID());
                            } else {
                                CHOSEN.put(p.getUUID(), m.id());
                            }
                        }
                    });
                    ctx.get().setPacketHandled(true);
                });
        CH.registerMessage(2, OpenRenameMsg.class, (m, b) -> {
            b.writeVarInt(m.entityId());
            b.writeUtf(m.name(), 64);
        }, b -> new OpenRenameMsg(b.readVarInt(), b.readUtf(64)), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> BagClient.openRename(m.entityId(), m.name())));
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(3, RenameMsg.class, (m, b) -> {
            b.writeVarInt(m.entityId());
            b.writeUtf(m.name(), 64);
        }, b -> new RenameMsg(b.readVarInt(), b.readUtf(64)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) {
                    rename(p, m);
                }
            });
            ctx.get().setPacketHandled(true);
        });
    }

    private static boolean mayEdit(ServerPlayer p, BagRegistry.Bag b) {
        return b.owner.equals(p.getUUID()) || p.getAbilities().instabuild || p.hasPermissions(2);
    }

    private static void rename(ServerPlayer p, RenameMsg m) {
        Entity e = p.level().getEntity(m.entityId());
        if (!(e instanceof BuildPieceEntity be) || be.kind() != BuildPiece.SLEEPING_BAG || p.distanceToSqr(e) > 64.0D) {
            return;
        }
        BagRegistry r = BagRegistry.get(p.getServer());
        BagRegistry.Bag b = r.get(be.group());
        String name = m.name().trim();
        if (b == null || name.isEmpty() || !mayEdit(p, b)) {
            return;
        }
        r.rename(b, name.length() > 24 ? name.substring(0, 24) : name);
    }

    /** the interact key on a bag: open the rename screen (only the owner) */
    public static void openRename(ServerPlayer p, BuildPieceEntity bag) {
        BagRegistry.Bag b = BagRegistry.get(p.getServer()).get(bag.group());
        if (b == null) {
            return;
        }
        if (!mayEdit(p, b)) {
            p.displayClientMessage(Component.literal("Это чужой спальник."), true);
            return;
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), new OpenRenameMsg(bag.getId(), b.name));
    }

    /** a player died: send him his bags for the death screen */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || p.getServer() == null) {
            return;
        }
        CHOSEN.remove(p.getUUID());
        MinecraftServer s = p.getServer();
        BagRegistry r = BagRegistry.get(s);
        List<Entry> l = new ArrayList<>();
        for (BagRegistry.Bag b : r.of(p.getUUID())) {
            l.add(new Entry(b.id, b.name, r.cooldownLeft(s, b)));
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), new ListMsg(l));
    }

    /**
     * Called after the respawn: if the player picked a bag that is still his and not cooling down, he is moved there.
     * @return true when he was moved
     */
    public static boolean respawnAtBag(ServerPlayer p) {
        Long id = CHOSEN.remove(p.getUUID());
        MinecraftServer s = p.getServer();
        if (id == null || s == null) {
            return false;
        }
        BagRegistry r = BagRegistry.get(s);
        BagRegistry.Bag b = r.get(id);
        if (b == null || !b.owner.equals(p.getUUID())) {
            return false;
        }
        if (r.cooldownLeft(s, b) > 0) {
            p.displayClientMessage(Component.literal("Спальник ещё перезаряжается."), true);
            return false;
        }
        ServerLevel lv = s.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.dim)));
        if (lv == null) {
            return false;
        }
        p.teleportTo(lv, b.x, b.y + 0.1D, b.z, p.getYRot(), 0.0F);
        p.fallDistance = 0.0F;
        r.startCooldown(s, b);
        p.displayClientMessage(Component.literal("Вы возродились: " + b.name), true);
        return true;
    }
}
