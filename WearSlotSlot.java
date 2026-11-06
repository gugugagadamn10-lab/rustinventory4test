package com.rustinv;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Menu slot that only accepts clothing for one Rust wear slot. */
public class WearSlotSlot extends Slot {
    private final WearSlot wear;

    public WearSlotSlot(Container container, int containerIndex, WearSlot wear) {
        super(container, containerIndex, 0, 0);
        this.wear = wear;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return WearSlot.of(stack) == wear;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}
