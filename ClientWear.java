package com.rustinv;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Client-side copy of the 3 extra clothing slots of every visible player (entityId -> stacks). */
public final class ClientWear {
    private static final Map<Integer, ItemStack[]> MAP = new HashMap<>();

    private ClientWear() {
    }

    public static void set(int entityId, ItemStack[] stacks) {
        MAP.put(entityId, stacks);
    }

    public static ItemStack[] get(int entityId) {
        return MAP.get(entityId);
    }

    public static void clear() {
        MAP.clear();
    }
}
