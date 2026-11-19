package com.rustinv;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Rust characters: on the first join every player gets one of COUNT looks (textures/char/char_N.png) at random and keeps
 * it for ever (deaths, relogs). The server tells every client who has which look; clients swap the skin of the players.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Characters {
    public static final int COUNT = 10;
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "characters"), () -> PROTOCOL, PROTOCOL::equals,
            PROTOCOL::equals);

    /** uuid -> look (1..COUNT); on the client: what the server told */
    public record Sync(UUID[] ids, int[] looks) {
    }

    private Characters() {
    }

    public static void init() {
        CH.registerMessage(0, Sync.class, (m, b) -> {
            b.writeVarInt(m.ids().length);
            for (int i = 0; i < m.ids().length; i++) {
                b.writeUUID(m.ids()[i]);
                b.writeVarInt(m.looks()[i]);
            }
        }, b -> {
            int n = b.readVarInt();
            UUID[] ids = new UUID[n];
            int[] lk = new int[n];
            for (int i = 0; i < n; i++) {
                ids[i] = b.readUUID();
                lk[i] = b.readVarInt();
            }
            return new Sync(ids, lk);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.apply(m)));
            ctx.get().setPacketHandled(true);
        });
    }

    // ------------------------------------------------------------------------------------------------ server
    public static final class Data extends SavedData {
        private static final String NAME = "rustinv_characters";
        public final Map<UUID, Integer> looks = new HashMap<>();

        public static Data get(MinecraftServer s) {
            return s.overworld().getDataStorage().computeIfAbsent(Data::load, Data::new, NAME);
        }

        private static Data load(CompoundTag t) {
            Data d = new Data();
            ListTag l = t.getList("L", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                CompoundTag c = l.getCompound(i);
                d.looks.put(c.getUUID("Id"), c.getInt("Look"));
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t) {
            ListTag l = new ListTag();
            for (Map.Entry<UUID, Integer> e : this.looks.entrySet()) {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", e.getKey());
                c.putInt("Look", e.getValue());
                l.add(c);
            }
            t.put("L", l);
            return t;
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.getServer() == null) {
            return;
        }
        Data d = Data.get(p.getServer());
        if (!d.looks.containsKey(p.getUUID())) {
            d.looks.put(p.getUUID(), 1 + p.getRandom().nextInt(COUNT));
            d.setDirty();
        }
        // everybody learns the new player, the new player learns everybody
        CH.send(PacketDistributor.ALL.noArg(), new Sync(new UUID[] {p.getUUID()}, new int[] {d.looks.get(p.getUUID())}));
        UUID[] ids = new UUID[d.looks.size()];
        int[] lk = new int[ids.length];
        int i = 0;
        for (Map.Entry<UUID, Integer> en : d.looks.entrySet()) {
            ids[i] = en.getKey();
            lk[i++] = en.getValue();
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), new Sync(ids, lk));
    }

    // ------------------------------------------------------------------------------------------------ client
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Client {
        private static final Map<UUID, Integer> LOOKS = new HashMap<>();
        private static final ResourceLocation[] TEX = new ResourceLocation[COUNT + 1];
        private static Field mapField;
        private static Field modelField;
        private static boolean searched;

        private Client() {
        }

        static void apply(Sync m) {
            for (int i = 0; i < m.ids().length; i++) {
                LOOKS.put(m.ids()[i], m.looks()[i]);
            }
            LOG.info("rustinventory: Characters: got {} looks from the server", m.ids().length);
        }

        private static void find() {
            searched = true;
            try {
                for (Field f : PlayerInfo.class.getDeclaredFields()) {
                    if (f.getType() == Map.class && mapField == null) {
                        f.setAccessible(true);
                        mapField = f;
                    } else if (f.getType() == String.class && modelField == null
                            && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                        f.setAccessible(true);
                        modelField = f;
                    }
                }
            } catch (Exception ex) {
                mapField = null;
            }
        }

        private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger();
        private static boolean logged;

        /** put the character texture into the PlayerInfo of the player (the real skin is loaded into the same map) */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void swap(Minecraft mc, AbstractClientPlayer p) {
            Integer look = LOOKS.get(p.getUUID());
            if (look == null || look < 1 || look > COUNT || mc.getConnection() == null) {
                return;
            }
            PlayerInfo info = mc.getConnection().getPlayerInfo(p.getUUID());
            if (info == null) {
                return;
            }
            if (!searched) {
                find();
            }
            if (mapField == null) {
                if (!logged) {
                    logged = true;
                    LOG.error("rustinventory: Characters: PlayerInfo texture map not found");
                }
                return;
            }
            if (TEX[look] == null) {
                TEX[look] = new ResourceLocation(RustInventoryMod.MODID, "textures/char/char_" + look + ".png");
            }
            try {
                Map map = (Map) mapField.get(info);
                map.put(com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.SKIN, TEX[look]);
                if (modelField != null) {
                    modelField.set(info, "default");
                }
                if (!logged) {
                    logged = true;
                    LOG.info("rustinventory: Characters: skin of {} set to char_{} (field {})", p.getName().getString(),
                            look, mapField.getName());
                }
            } catch (Exception ex) {
                LOG.error("rustinventory: Characters: cannot set the skin: " + ex);
                mapField = null;
            }
        }

        /** right before a player is drawn: the skin may have been replaced by the loader since the frame began */
        @SubscribeEvent
        public static void before(net.minecraftforge.client.event.RenderPlayerEvent.Pre ev) {
            if (ev.getEntity() instanceof AbstractClientPlayer p) {
                swap(Minecraft.getInstance(), p);
            }
        }

        @SubscribeEvent
        public static void frame(TickEvent.RenderTickEvent ev) {
            Minecraft mc = Minecraft.getInstance();
            if (ev.phase != TickEvent.Phase.START || mc.level == null || mc.getConnection() == null
                    || LOOKS.isEmpty()) {
                return;
            }
            for (AbstractClientPlayer p : mc.level.players()) {
                swap(mc, p);
            }
        }

        @SubscribeEvent
        public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
            LOOKS.clear();
        }
    }
}
