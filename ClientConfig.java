package com.rustinv;

import net.minecraftforge.common.ForgeConfigSpec;

public class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BELT_SIZE;
    public static final ForgeConfigSpec.IntValue HOVER_MS;
    public static final ForgeConfigSpec.IntValue BG_DIM;
    public static final ForgeConfigSpec.BooleanValue BG_BLUR;
    public static final ForgeConfigSpec.BooleanValue TAB_APPLIED;
    public static final ForgeConfigSpec.BooleanValue CRAFT_APPLIED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        BELT_SIZE = b.comment("How many hotbar slots can be held in hands (6 = Rust style, 9 = vanilla). Slots beyond it act as plain storage.")
                .defineInRange("beltSize", 6, 1, 9);
        HOVER_MS = b.comment("How long (ms) H / right mouse button must be held over an item to move it (hover loot)")
                .defineInRange("hoverLootMs", 300, 50, 3000);
        BG_DIM = b.comment("Dark green dimming of the world behind menus, percent (0 = none)")
                .defineInRange("dimPercent", 10, 0, 100);
        BG_BLUR = b.comment("Blur the world behind menus")
                .define("blurEnabled", true);
        TAB_APPLIED = b.comment("Internal: inventory key was switched to Tab once").define("tabInventoryApplied", false);
        CRAFT_APPLIED = b.comment("Internal: craft key Q applied once (drop moved to G)").define("craftKeyApplied", false);
        SPEC = b.build();
    }
}
