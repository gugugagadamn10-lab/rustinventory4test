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
    private static final String[] COMPONENTS = {"metal_pipe", "gears", "metal_spring", "sheet_metal", "tarp", "road_signs"};
    /** {item id, count, weight} */
    private static final Object[][] ITEMS = {
            {"jeg:scrap", 5, 100}, {"jeg:revolver", 1, 3}, {"minecraft:iron_pickaxe", 1, 30}, {"minecraft:iron_axe", 1, 30},
            {"jeg:compound_bow", 1, 10}, {"jeg:double_barrel_shotgun", 1, 5}, {"jeg:waterpipe_shotgun", 1, 7}};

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

    private boolean military() {
        return getBlockState().getBlock() instanceof MilitaryCrateBlock;
    }

    private void fillMilitary() {
        RandomSource r = level.random;
        List<ItemStack> loot = new ArrayList<>();
        loot.add(stack("jeg:scrap", 10));
        if (r.nextFloat() < 0.30F) {
            // {id, weight}; "chainsaw" also gives 50 low quality fuel
            Object[][] pool = {{"jeg:dummy_tommy", 3}, {"jeg:semi_auto_rifle", 2}, {"jeg:semi_auto_pistol", 5}, {"jeg:pump_shotgun", 6},
                    {"jeg:custom_smg", 4}, {"jeg:rocket_launcher", 3}, {"jeg:chainsaw", 3}, {"rustinventory:metal_kilt", 6},
                    {"rustinventory:coffee_helmet", 8}, {"rustinventory:roadsign_jacket", 7}, {"rustinventory:metal_boots", 10}};
            int total = 0;
            for (Object[] o : pool) total += (Integer) o[1];
            int roll = r.nextInt(total);
            for (Object[] o : pool) {
                roll -= (Integer) o[1];
                if (roll < 0) {
                    ItemStack st = stack((String) o[0], 1);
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
        respawnAt = level.getGameTime() + (military() ? MILITARY_RESPAWN : RESPAWN_TICKS);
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
