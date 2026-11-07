package com.rustinv;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 6 input slots (0-5), 6 output slots (6-11). Every 5 s the whole stacks of all input slots are recycled. */
public class RecyclerBE extends BlockEntity {
    public static final int CYCLE = 5 * 20;
    public final SimpleContainer inv = new SimpleContainer(12) {
        @Override
        public void setChanged() {
            super.setChanged();
            RecyclerBE.this.setChanged();
        }
    };
    private boolean running;
    private int progress;

    public final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return i == 0 ? (running ? 1 : 0) : progress;
        }

        @Override
        public void set(int i, int v) {
            if (i == 0) running = v != 0;
            else progress = v;
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public RecyclerBE(BlockPos pos, BlockState state) {
        super(BoatRegistry.RECYCLER_BE.get(), pos, state);
    }

    public void toggle() {
        if (running) {
            running = false;
            progress = 0;
        } else if (hasInput()) {
            running = true;
            progress = 0;
        }
        setChanged();
    }

    private boolean hasInput() {
        for (int i = 0; i < 6; i++) if (RecyclerRecipes.of(inv.getItem(i)) != null) return true;
        return false;
    }

    public void serverTick() {
        if (!running) return;
        if (!hasInput()) {
            running = false;
            progress = 0;
            return;
        }
        if (++progress < CYCLE) return;
        progress = 0;
        if (!process()) running = false;
        else if (!hasInput()) running = false;
        setChanged();
    }

    /** Recycles everything in the input slots at once; false if the outputs have no room. */
    private boolean process() {
        SimpleContainer sim = new SimpleContainer(6);
        for (int i = 0; i < 6; i++) sim.setItem(i, inv.getItem(6 + i).copy());
        boolean any = false;
        for (int i = 0; i < 6; i++) {
            ItemStack in = inv.getItem(i);
            List<RecyclerRecipes.Out> outs = RecyclerRecipes.of(in);
            if (outs == null) continue;
            any = true;
            for (RecyclerRecipes.Out o : outs) {
                ItemStack res = RecyclerRecipes.make(o, in.getCount());
                while (!res.isEmpty()) {
                    int n = Math.min(res.getCount(), res.getMaxStackSize());
                    ItemStack part = res.split(n);
                    if (!sim.addItem(part).isEmpty()) return false;
                }
            }
        }
        if (!any) return false;
        for (int i = 0; i < 6; i++) {
            if (RecyclerRecipes.of(inv.getItem(i)) != null) inv.setItem(i, ItemStack.EMPTY);
            inv.setItem(6 + i, sim.getItem(i));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", inv.createTag());
        tag.putBoolean("Running", running);
        tag.putInt("Progress", progress);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        inv.fromTag(tag.getList("Items", 10));
        running = tag.getBoolean("Running");
        progress = tag.getInt("Progress");
    }
}
