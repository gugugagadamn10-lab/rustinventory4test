package com.rustinv;

import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/** Client side of the sleeping bags: the list for the death screen and the rename screen. */
public final class BagClient {
    private static List<BagNet.Entry> list = List.of();
    private static long receivedAt;

    private BagClient() {
    }

    public static void setList(List<BagNet.Entry> l) {
        list = l;
        receivedAt = Util.getMillis();
    }

    public static List<BagNet.Entry> list() {
        return list;
    }

    /** seconds left on the cooldown of this bag (counted down on the client) */
    public static int secondsLeft(BagNet.Entry e) {
        long ms = e.cd() * 50L - (Util.getMillis() - receivedAt);
        return ms <= 0L ? 0 : (int) ((ms + 999L) / 1000L);
    }

    public static void openRename(int entityId, String name) {
        Minecraft.getInstance().setScreen(new BagRenameScreen(entityId, name));
    }
}
