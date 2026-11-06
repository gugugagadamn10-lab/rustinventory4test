package com.rustinv;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Menu slot that only accepts clothing for one Rust wear slot. */
public class WearSlotSlot extends Slot {
    private final WearSlot wear;
    private final Player owner;

    public WearSlotSlot(Player owner, Container container, int containerIndex, WearSlot wear) {
        super(container, containerIndex, 0, 0);
        this.wear = wear;
        this.owner = owner;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return wear.accepts(WearSlot.of(stack)) && !WearManager.conflict(owner, wear, stack);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}
