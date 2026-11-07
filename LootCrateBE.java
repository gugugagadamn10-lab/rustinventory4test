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

    private boolean active() {
        return getBlockState().getValue(LootCrateBlock.ACTIVE);
    }

    private void onInvChanged() {
        if (level == null || level.isClientSide || !active() || !inv.isEmpty()) return;
        respawnAt = level.getGameTime() + RESPAWN_TICKS;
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
