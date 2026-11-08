package com.rustinv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

/** Server side of the craft queue: 5 s per item, ingredients are taken on queueing and refunded on cancel. */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CraftServer {
    private static final class State {
        final List<CraftRecipes.Recipe> q = new ArrayList<>();
        int progress;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private CraftServer() {
    }

    private static State state(ServerPlayer sp) {
        return STATES.computeIfAbsent(sp.getUUID(), k -> new State());
    }

    private static void sync(ServerPlayer sp) {
        State s = state(sp);
        List<String> ids = new ArrayList<>();
        for (CraftRecipes.Recipe r : s.q) {
            ids.add(r.id());
        }
        CraftNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp),
                new CraftNet.SyncPkt(ids, CraftRecipes.CRAFT_TICKS - s.progress));
    }

    public static void queue(ServerPlayer sp, String id, int qty) {
        CraftRecipes.Recipe r = CraftRecipes.byId(id);
        if (r == null) {
            return;
        }
        State s = state(sp);
        int n = Math.min(Math.max(1, qty), CraftRecipes.MAX_QUEUE - s.q.size());
        for (int k = 0; k < n; k++) {
            if (!CraftRecipes.canCraft(sp, r, 1)) {
                break;
            }
            for (CraftRecipes.Ing i : r.ing()) {
                CraftRecipes.take(sp, i.get(), i.n());
            }
            s.q.add(r);
        }
        sp.inventoryMenu.broadcastChanges();
        sync(sp);
    }

    private static void refund(ServerPlayer sp, CraftRecipes.Recipe r) {
        for (CraftRecipes.Ing i : r.ing()) {
            CraftRecipes.give(sp, i.get(), i.n());
        }
    }

    public static void cancel(ServerPlayer sp, int index) {
        State s = state(sp);
        if (index < 0 || index >= s.q.size()) {
            return;
        }
        refund(sp, s.q.remove(index));
        if (index == 0) {
            s.progress = 0;
        }
        sp.inventoryMenu.broadcastChanges();
        sync(sp);
    }

    private static void refundAll(ServerPlayer sp) {
        State s = state(sp);
        for (CraftRecipes.Recipe r : s.q) {
            refund(sp, r);
        }
        s.q.clear();
        s.progress = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer sp)) {
            return;
        }
        State s = STATES.get(sp.getUUID());
        if (s == null || s.q.isEmpty()) {
            return;
        }
        s.progress++;
        if (s.progress >= CraftRecipes.CRAFT_TICKS) {
            CraftRecipes.Recipe r = s.q.remove(0);
            s.progress = 0;
            CraftRecipes.give(sp, CraftRecipes.lookup(r.out()), r.outN());
            sync(sp);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            STATES.remove(sp.getUUID());
            sync(sp);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            refundAll(sp);
            STATES.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            refundAll(sp);
            sync(sp);
        }
    }
}
