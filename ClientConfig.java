package com.rustinv;

import net.minecraftforge.common.ForgeConfigSpec;

public class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BELT_SIZE;
    public static final ForgeConfigSpec.IntValue HOVER_MS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        BELT_SIZE = b.comment("How many hotbar slots can be held in hands (6 = Rust style, 9 = vanilla). Slots beyond it act as plain storage.")
                .defineInRange("beltSize", 6, 1, 9);
        HOVER_MS = b.comment("How long (ms) H / right mouse button must be held over an item to move it (hover loot)")
                .defineInRange("hoverLootMs", 300, 50, 3000);
        SPEC = b.build();
    }
}
