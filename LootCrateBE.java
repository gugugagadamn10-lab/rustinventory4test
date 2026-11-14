package com.rustinv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

public class LootCrateBE extends BlockEntity {
    public static final int RESPAWN_TICKS = 5 * 60 * 20;
    public static final int MILITARY_RESPAWN = 7 * 60 * 20;
    public static final int ELITE_RESPAWN = 15 * 60 * 20;
    /** elite crate loot: {id, min, max, chance %}; scrap is always there, then entries are tried in random order */
    private static final Object[][] ELITE = {
            {"jeg:tech_trash", 2, 9, 28}, {"rustinventory:metal_pipe", 5, 15, 28}, {"jeg:gunmetal_ingot", 15, 70, 28},
            {"rustinventory:rifle_body", 1, 3, 23}, {"jeg:pistol_ammo", 15, 48, 10}, {"jeg:rifle_ammo", 8, 50, 7},
            {"jeg:double_barrel_shotgun", 1, 1, 7}, {"jeg:grenade", 1, 6, 7}, {"jeg:semi_auto_pistol", 1, 2, 7},
            {"minecraft:magma_cream", 35, 35, 7}, {"jeg:assault_rifle", 1, 1, 4}, {"jeg:bolt_action_rifle", 1, 1, 4},
            {"jeg:dummy_tommy", 1, 1, 3}, {"jeg:custom_smg", 1, 1, 3}, {"rustinventory:metal_chestplate", 1, 2, 2},
            {"jeg:silencer", 1, 2, 2}, {"jeg:explosive_charge", 1, 2, 2}, {"jeg:combat_pistol", 1, 1, 2},
            {"jeg:laser_pointer", 1, 2, 2}, {"rustinventory:metal_mask", 1, 2, 2}, {"jeg:combat_scope", 1, 2, 2},
            {"jeg:semi_auto_rifle", 1, 2, 2}, {"jeg:telescopic_sight", 1, 1, 1}, {"jeg:pump_shotgun", 1, 2, 1},
            {"jeg:holographic_sight", 1, 2, 1}, {"jeg:rocket_launcher", 1, 1, 1},
            {"jeg:rusty_striker", 1, 1, 1}, {"minecraft:netherite_pickaxe", 1, 1, 1}};
    private static final String[] COMPONENTS = {"metal_pipe", "gears", "metal_spring", "sheet_metal", "tarp", "road_signs"};
    /** {item id, count, weight} */
    private static final Object[][] ITEMS = {
            {"jeg:scrap", 5, 100}, {"jeg:revolver", 1, 3}, {"minecraft:iron_pickaxe", 1, 30}, {"minecraft:iron_axe", 1, 30},
            {"jeg:compound_bow", 1, 10}, {"jeg:double_barrel_shotgun", 1, 5}, {"jeg:waterpipe_shotgun", 1, 7},
            {"rustinventory:tshirt", 1, 20}, {"rustinventory:rioter_helmet", 1, 8}};
    private static final String[] HEAVY = {"rustinventory:heavy_helmet", "rustinventory:heavy_chestplate",
            "rustinventory:heavy_leggings"};

    public final SimpleContainer inv = new SimpleContainer(5) {
        @Override
        public void setChanged() {
            super.setChanged();
            LootCrateBE.this.setChanged();
            LootCrateBE.this.onInvChanged();
        }
    };
    private long respawnAt;

    public LootCrateBE(BlockPos pos, BlockState state) {
        super(BoatRegistry.CRATE_BE.get(), pos, state);
    }

    /** factory used by the elite crate block entity type */
    static LootCrateBE new0(BlockPos pos, BlockState state) {
        return new LootCrateBE(EliteCrate.BE.get(), pos, state);
    }

    /** for crates that have their own block entity type (the elite crate) */
    public LootCrateBE(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private boolean military() {
        return getBlockState().getBlock() instanceof MilitaryCrateBlock;
    }

    private boolean elite() {
        return getBlockState().getBlock() instanceof EliteCrateBlock;
    }

    private void fillElite() {
        RandomSource r = level.random;
        List<ItemStack> loot = new ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        loot.add(stack("jeg:scrap", 25));
        used.add("jeg:scrap");
        List<Object[]> list = new ArrayList<>(List.of(ELITE));
        Collections.shuffle(list, new java.util.Random(r.nextLong()));
        // first pass: every entry is tried with its own chance
        for (Object[] o : list) {
            if (loot.size() >= 5) break;
            if (r.nextInt(100) >= (Integer) o[3]) continue;
            addElite(loot, used, o, r);
        }
        // not full yet: fill the rest by weight (the chances are the weights), always 5 slots
        int guard = 0;
        while (loot.size() < 5 && guard++ < 200) {
            int total = 0;
            for (Object[] o : ELITE) if (!used.contains(o[0])) total += (Integer) o[3];
            if (total <= 0) break;
            int roll = r.nextInt(total);
            for (Object[] o : ELITE) {
                if (used.contains(o[0])) continue;
                roll -= (Integer) o[3];
                if (roll < 0) {
                    addElite(loot, used, o, r);
                    break;
                }
            }
        }
        int slot = 0;
        for (ItemStack st : loot) {
            if (!st.isEmpty() && slot < 5) inv.setItem(slot++, st);
        }
    }

    private void addElite(List<ItemStack> loot, java.util.Set<String> used, Object[] o, RandomSource r) {
        int min = (Integer) o[1];
        int max = (Integer) o[2];
        used.add((String) o[0]);
        ItemStack st = stack((String) o[0], min + r.nextInt(max - min + 1));
        if (st.isEmpty()) return;
        // items that do not stack (guns, armor, ...) come one at a time
        st.setCount(Math.max(1, Math.min(st.getCount(), st.getMaxStackSize())));
        if (o[0].equals("minecraft:magma_cream")) {
            st.setHoverName(net.minecraft.network.chat.Component.literal("Топливо низкого качества")
                    .withStyle(s -> s.withItalic(false)));
        }
        loot.add(st);
    }

    private void fillMilitary() {
        RandomSource r = level.random;
        List<ItemStack> loot = new ArrayList<>();
        loot.add(stack("jeg:scrap", 10));
        if (r.nextFloat() < 0.30F) {
            // {id, weight}; "chainsaw" also gives 50 low quality fuel
            Object[][] pool = {{"jeg:dummy_tommy", 3}, {"jeg:semi_auto_rifle", 2}, {"jeg:semi_auto_pistol", 5}, {"jeg:pump_shotgun", 6},
                    {"jeg:custom_smg", 4}, {"jeg:rocket_launcher", 3}, {"jeg:chainsaw", 3}, {"rustinventory:metal_kilt", 6},
                    {"rustinventory:coffee_helmet", 8}, {"rustinventory:roadsign_jacket", 7}, {"rustinventory:metal_boots", 10},
                    {"jeg:holographic_sight", 5}, {"minecraft:dragon_breath", 8}, {"heavy_random", 2},
                    {"rustinventory:roadsign_gloves", 8}, {"rustinventory:hoodie", 8}};
            int total = 0;
            for (Object[] o : pool) total += (Integer) o[1];
            int roll = r.nextInt(total);
            for (Object[] o : pool) {
                roll -= (Integer) o[1];
                if (roll < 0) {
                    String id = (String) o[0];
                    if (id.equals("heavy_random")) id = HEAVY[r.nextInt(HEAVY.length)]; // one bulletproof piece
                    ItemStack st = stack(id, 1);
                    if (!st.isEmpty()) loot.add(st);
                    if (o[0].equals("jeg:chainsaw")) {
                        ItemStack fuel = new ItemStack(Items.MAGMA_CREAM, 50);
                        fuel.setHoverName(net.minecraft.network.chat.Component.literal("Топливо низкого качества")
                                .withStyle(s -> s.withItalic(false)));
                        loot.add(fuel);
                    }
                    break;
                }
            }
        }
        // components: one guaranteed, sometimes a second different one. {id, count}
        Object[][] comps = {{"rustinventory:metal_pipe", 6}, {"rustinventory:gears", 2}, {"rustinventory:metal_spring", 1},
                {"rustinventory:road_signs", 2}, {"rustinventory:semi_auto_body", 1}, {"rustinventory:rifle_body", 1}, {"jeg:tech_trash", 1}};
        List<Object[]> list = new ArrayList<>(List.of(comps));
        Collections.shuffle(list, new java.util.Random(r.nextLong()));
        loot.add(stack((String) list.get(0)[0], (Integer) list.get(0)[1]));
        if (r.nextFloat() < 0.25F) loot.add(stack((String) list.get(1)[0], (Integer) list.get(1)[1]));
        int slot = 0;
        for (ItemStack st : loot) {
            if (!st.isEmpty() && slot < 5) inv.setItem(slot++, st);
        }
    }

    private boolean active() {
        return getBlockState().getValue(LootCrateBlock.ACTIVE);
    }

    private void onInvChanged() {
        if (level == null || level.isClientSide || !active() || !inv.isEmpty()) return;
        respawnAt = level.getGameTime() + (elite() ? ELITE_RESPAWN : military() ? MILITARY_RESPAWN : RESPAWN_TICKS);
        level.setBlock(worldPosition, getBlockState().setValue(LootCrateBlock.ACTIVE, false), 3);
    }

    public void serverTick() {
        if (level == null) return;
        if (active()) {
            if (inv.isEmpty()) fill(); // freshly placed
        } else if (level.getGameTime() >= respawnAt) {
            level.setBlock(worldPosition, getBlockState().setValue(LootCrateBlock.ACTIVE, true), 3);
            fill();
        }
    }

    private static ItemStack stack(String id, int count) {
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return it == null || it == Items.AIR ? ItemStack.EMPTY : new ItemStack(it, count);
    }

    private void fill() {
        if (elite()) {
            fillElite();
            return;
        }
        if (military()) {
            fillMilitary();
            return;
        }
        RandomSource r = level.random;
        List<ItemStack> loot = new ArrayList<>();
        // scrap is always there
        loot.add(stack("jeg:scrap", 5));
        // 50%: one extra item, weighted by the listed chances
        if (r.nextFloat() < 0.5F) {
            int total = 0;
            for (int i = 1; i < ITEMS.length; i++) total += (Integer) ITEMS[i][2];
            int roll = r.nextInt(total);
            for (int i = 1; i < ITEMS.length; i++) {
                roll -= (Integer) ITEMS[i][2];
                if (roll < 0) {
                    ItemStack st = stack((String) ITEMS[i][0], (Integer) ITEMS[i][1]);
                    if (!st.isEmpty()) loot.add(st);
                    break;
                }
            }
        }
        List<String> comps = new ArrayList<>(List.of(COMPONENTS));
        Collections.shuffle(comps, new java.util.Random(r.nextLong()));
        loot.add(stack("rustinventory:" + comps.get(0), 1));
        if (r.nextFloat() < 0.25F) loot.add(stack("rustinventory:" + comps.get(1), 1));
        // one after another, starting from the first slot
        int slot = 0;
        for (ItemStack st : loot) {
            if (!st.isEmpty() && slot < 5) inv.setItem(slot++, st);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", inv.createTag());
        tag.putLong("RespawnAt", respawnAt);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        inv.fromTag(tag.getList("Items", 10));
        respawnAt = tag.getLong("RespawnAt");
    }
}
